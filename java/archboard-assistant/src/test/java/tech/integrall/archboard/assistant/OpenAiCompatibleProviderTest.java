package tech.integrall.archboard.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.assistente.AssistantToolSpecs;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Provedor compatível com a API da OpenAI contra um servidor falso no formato do OpenRouter (ADR-026, item 3). */
class OpenAiCompatibleProviderTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String CHAVE = "sk-or-chave-secreta";

    private HttpServer server;
    private final AtomicReference<String> corpo = new AtomicReference<>();
    private final AtomicReference<String> autorizacao = new AtomicReference<>();
    private final AtomicReference<String> caminho = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String resposta = "";

    @BeforeEach
    void subir() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            caminho.set(ex.getRequestURI().getPath());
            autorizacao.set(ex.getRequestHeaders().getFirst("Authorization"));
            corpo.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = resposta.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", status == 200 ? "text/event-stream" : "application/json");
            ex.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = ex.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
    }

    @AfterEach
    void descer() {
        server.stop(0);
    }

    private OpenAiCompatibleProvider provedor() {
        return new OpenAiCompatibleProvider("http://127.0.0.1:" + server.getAddress().getPort() + "/api/v1", CHAVE);
    }

    private static ModelProvider.Request pedido() {
        return new ModelProvider.Request("anthropic/claude-haiku-5.5", List.of(
                ModelProvider.Message.system("prompt"),
                ModelProvider.Message.user("Adicione um medidor"),
                ModelProvider.Message.assistant(null, List.of(new ModelProvider.ToolCall("c1", "listDatasets", "{}"))),
                ModelProvider.Message.tool("c1", "[{\"key\":\"metas\"}]")), AssistantToolSpecs.definitions());
    }

    @Test
    void textoEmPedacosChamadaFragmentadaEUsoNoUltimoPedaco() {
        resposta = """
                : OPENROUTER PROCESSING

                data: {"choices":[{"delta":{"role":"assistant","content":"Encontrei "},"finish_reason":null}]}

                data: {"choices":[{"delta":{"content":"metas."},"finish_reason":null}]}

                data: {"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call_1","type":"function","function":{"name":"proposePatch","arguments":"{\\"summary\\":"}}]},"finish_reason":null}]}

                data: {"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"\\"Medidor\\",\\"ops\\":[]}"}}]},"finish_reason":null}]}

                data: {"choices":[{"delta":{"tool_calls":[{"index":1,"id":"call_2","function":{"name":"renderDraft","arguments":"{}"}}]},"finish_reason":"tool_calls"}]}

                data: {"choices":[{"delta":{},"finish_reason":"tool_calls"}],"usage":{"prompt_tokens":1200,"completion_tokens":80,"total_tokens":1280}}

                data: [DONE]

                """;
        List<String> pedacos = new ArrayList<>();
        ModelProvider.Turn t = provedor().complete(pedido(), pedacos::add, () -> false);

        assertThat(pedacos).containsExactly("Encontrei ", "metas.");
        assertThat(t.text()).isEqualTo("Encontrei metas.");
        assertThat(t.toolCalls()).containsExactly(
                new ModelProvider.ToolCall("call_1", "proposePatch", "{\"summary\":\"Medidor\",\"ops\":[]}"),
                new ModelProvider.ToolCall("call_2", "renderDraft", "{}"));
        assertThat(t.totalTokens()).isEqualTo(1280);
        assertThat(t.finishReason()).isEqualTo("tool_calls");

        assertThat(caminho.get()).isEqualTo("/api/v1/chat/completions");
        assertThat(autorizacao.get()).isEqualTo("Bearer " + CHAVE);
        JsonNode body = JSON.readTree(corpo.get());
        assertThat(body.path("model").asString()).isEqualTo("anthropic/claude-haiku-5.5");
        assertThat(body.path("stream").asBoolean()).isTrue();
        assertThat(body.path("stream_options").path("include_usage").asBoolean()).isTrue();
        assertThat(body.path("tools")).hasSize(6);
        assertThat(body.path("tools").get(0).path("function").path("name").asString()).isEqualTo("listWidgetTypes");
        JsonNode chamada = body.path("messages").get(2);
        assertThat(chamada.path("content").isNull()).isTrue();
        assertThat(chamada.path("tool_calls").get(0).path("function").path("name").asString()).isEqualTo("listDatasets");
        assertThat(body.path("messages").get(3).path("tool_call_id").asString()).isEqualTo("c1");
        // A chave só vai no cabeçalho.
        assertThat(corpo.get()).doesNotContain(CHAVE);
    }

    @Test
    void statusDeErroSemVazarAChave() {
        status = 401;
        resposta = "{\"error\": {\"message\": \"No auth credentials found\", \"code\": 401}}";
        assertThatThrownBy(() -> provedor().complete(pedido(), s -> { }, () -> false))
                .isInstanceOfSatisfying(ModelProviderException.class, e -> {
                    assertThat(e.code()).isEqualTo(ModelProviderException.STATUS);
                    assertThat(e.status()).isEqualTo(401);
                    assertThat(e.getMessage()).doesNotContain(CHAVE);
                });
    }

    @Test
    void erroNoMeioDoStream() {
        resposta = """
                data: {"choices":[{"delta":{"content":"Começando"},"finish_reason":null}]}

                data: {"error":{"code":502,"message":"Provider returned error"},"choices":[{"delta":{},"finish_reason":"error"}]}

                """;
        assertThatThrownBy(() -> provedor().complete(pedido(), s -> { }, () -> false))
                .isInstanceOfSatisfying(ModelProviderException.class, e -> assertThat(e.code()).isEqualTo(ModelProviderException.RESPONSE));
    }

    @Test
    void designerFechadoParaDeLer() {
        resposta = """
                data: {"choices":[{"delta":{"content":"um"},"finish_reason":null}]}

                data: {"choices":[{"delta":{"content":"dois"},"finish_reason":null}]}

                data: [DONE]

                """;
        List<String> pedacos = new ArrayList<>();
        ModelProvider.Turn t = provedor().complete(pedido(), pedacos::add, () -> !pedacos.isEmpty());
        assertThat(pedacos).containsExactly("um");
        assertThat(t.text()).isEqualTo("um");
    }

    @Test
    void semServidorERedeInalcancavel() {
        OpenAiCompatibleProvider p = new OpenAiCompatibleProvider("http://127.0.0.1:1/api/v1", CHAVE);
        assertThatThrownBy(() -> p.complete(pedido(), s -> { }, () -> false))
                .isInstanceOfSatisfying(ModelProviderException.class, e -> assertThat(e.code()).isEqualTo(ModelProviderException.UNREACHABLE));
    }

    @Test
    void versaoDoPromptEstavel() {
        DefaultDesignAssistant a = new DefaultDesignAssistant(provedor());
        assertThat(a.promptVersion()).startsWith("sha256:").hasSize(7 + 64).isEqualTo(new DefaultDesignAssistant(provedor()).promptVersion());
    }
}
