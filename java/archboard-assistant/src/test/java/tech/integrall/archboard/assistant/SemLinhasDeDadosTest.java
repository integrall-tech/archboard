package tech.integrall.archboard.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.assistente.AssistantRequest;
import tech.integrall.archboard.core.assistente.AssistantToolbox;
import tech.integrall.archboard.core.assistente.PatchValidator;
import tech.integrall.archboard.core.assistente.WidgetTypeCatalog;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinitions;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Nenhuma linha de dados vai ao modelo com o envio de amostras desligado (add-design-assistant, 5.3; spec
 * design-assistant, cenário "Opção desligada"). Confere no que de fato sai pela rede para o provedor: o corpo de toda
 * chamada, com o agente pedindo a lista de datasets e o contexto do painel.
 */
class SemLinhasDeDadosTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    /** Valores que só existem nas linhas dos datasets. */
    private static final String VALOR = "987654.321";
    private static final String NOME = "Vendedora Marcadora";

    private HttpServer server;
    private final List<String> corpos = new CopyOnWriteArrayList<>();
    private final AtomicInteger n = new AtomicInteger();

    @BeforeEach
    void subir() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            corpos.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            // Primeiro turno: o agente pede datasets e contexto; segundo: responde em texto.
            String sse = n.getAndIncrement() == 0
                    ? "data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"a\",\"function\":{\"name\":\"listDatasets\",\"arguments\":\"{}\"}},"
                      + "{\"index\":1,\"id\":\"b\",\"function\":{\"name\":\"getDashboardContext\",\"arguments\":\"{}\"}}]},\"finish_reason\":\"tool_calls\"}]}\n\n"
                      + "data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"tool_calls\"}],\"usage\":{\"total_tokens\":500}}\n\ndata: [DONE]\n\n"
                    : "data: {\"choices\":[{\"delta\":{\"content\":\"Entendi os campos.\"},\"finish_reason\":\"stop\"}]}\n\n"
                      + "data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}],\"usage\":{\"total_tokens\":700}}\n\ndata: [DONE]\n\n";
            byte[] b = sse.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "text/event-stream");
            ex.sendResponseHeaders(200, b.length);
            try (OutputStream out = ex.getResponseBody()) {
                out.write(b);
            }
        });
        server.start();
    }

    @AfterEach
    void descer() {
        server.stop(0);
    }

    private void conversar(AssistantToolbox.SampleSource amostras) {
        AssistantToolbox.Builder b = AssistantToolbox.builder()
                .widgetTypes(WidgetTypeCatalog.parse(JSON.readTree(
                        "[{\"type\": \"ranking\", \"typeVersion\": 1, \"category\": \"table\", \"aiDescription\": \"Maiores.\"}]"), List.of("*")))
                .datasets(List.of(DatasetDefinitions.parse(JSON.readTree("""
                        {"key": "vendas.por-vendedor", "name": "Vendas por vendedor", "type": "static", "scope": {"tenant": "required"},
                         "output": [{"field": "vendedor", "type": "string", "role": "dimension"}, {"field": "total", "type": "number", "role": "measure"}],
                         "definition": {"rows": [{"vendedor": "%s", "total": %s}]}}""".formatted(NOME, VALOR)), false, null)))
                .dashboard((ObjectNode) JSON.readTree("""
                        {"schemaVersion": 1, "name": "P", "layout": {"mode": "grid", "columns": 24, "rowHeight": 16, "gap": 8, "breakpoints": {}},
                         "widgets": [{"id": "w1", "type": "ranking", "typeVersion": 1, "placement": {"lg": {"x": 0, "y": 0, "w": 6, "h": 6}},
                                      "data": {"dataset": "vendas.por-vendedor"}}]}"""))
                .validator(new PatchValidator(new DashboardFormat()))
                .budget(new AssistantToolbox.Budget(20_000, 12))
                .events(e -> { });
        if (amostras != null) {
            b.samples(amostras, 5);
        }
        new DefaultDesignAssistant(new OpenAiCompatibleProvider("http://127.0.0.1:" + server.getAddress().getPort() + "/v1", "k"))
                .respond(new AssistantRequest("s", "pt-BR", "m", List.of(), "Monte um ranking", () -> false), b.build(), e -> { });
    }

    // Cenário: Opção desligada — nenhuma chamada ao modelo contém valores vindos de datasets.
    @Test
    void comAsAmostrasDesligadasNenhumaLinhaSai() {
        conversar(null);
        assertThat(corpos).hasSize(2);
        // A segunda chamada leva os resultados de listDatasets e getDashboardContext: campos sim, linhas não.
        assertThat(corpos.get(1)).contains("vendas.por-vendedor").contains("vendedor");
        assertThat(String.join("\n", corpos)).doesNotContain(VALOR).doesNotContain(NOME);
    }

    @Test
    void comAsAmostrasLigadasAsLinhasDaAmostraSaem() {
        conversar((key, max) -> List.of(Map.of("vendedor", NOME, "total", Double.parseDouble(VALOR))));
        assertThat(corpos.get(1)).contains(NOME);
    }
}
