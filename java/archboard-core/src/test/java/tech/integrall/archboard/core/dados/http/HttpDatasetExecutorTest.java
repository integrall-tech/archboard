package tech.integrall.archboard.core.dados.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.InMemoryConnectionStore;
import tech.integrall.archboard.core.dados.conexao.ConnectionKind;
import tech.integrall.archboard.core.dados.conexao.StoredConnection;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinition;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinitions;
import tech.integrall.archboard.core.dados.execucao.DataQueryException;
import tech.integrall.archboard.core.dados.execucao.DatasetQuery;
import tech.integrall.archboard.core.dados.execucao.DatasetResult;
import tech.integrall.archboard.core.dados.execucao.DateRange;
import tech.integrall.archboard.core.dados.execucao.ScopeBinding;
import tech.integrall.archboard.core.dados.saida.HostResolver;
import tech.integrall.archboard.core.dados.saida.OutboundException;
import tech.integrall.archboard.core.dados.saida.OutboundPolicy;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.seguranca.AesGcmSecretCipher;
import tools.jackson.databind.json.JsonMapper;

/**
 * Dataset http contra um servidor local (RFC-002, seção 3.1; spec realtime-data). O servidor escuta em
 * 127.0.0.1: com o bloqueio de endereços privados desligado e o host na lista, a chamada sai; ligado, é recusada.
 */
class HttpDatasetExecutorTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private HttpServer server;
    private final AtomicReference<HttpExchange> ultima = new AtomicReference<>();
    private final AtomicReference<String> corpoRecebido = new AtomicReference<>();
    private final InMemoryConnectionStore conexoes = new InMemoryConnectionStore();
    private final AesGcmSecretCipher cifra = new AesGcmSecretCipher("k1:" + Base64.getEncoder().encodeToString(new byte[32]));
    private final Scope escopo = new Scope("t1", "ana", Set.of(), Map.of("vendedorId", 42));
    private final ScopeBinding binding = new ScopeBinding("t1", "ana", "vendedorId", 42, false);

    @FunctionalInterface
    private interface Resposta {
        void responder(HttpExchange ex) throws IOException;
    }

    private Resposta resposta;

    @BeforeEach
    void subir() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", ex -> {
            ultima.set(ex);
            corpoRecebido.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            resposta.responder(ex);
            ex.close();
        });
        server.start();
        conexoes.save("t1", new StoredConnection("erp.api", ConnectionKind.HTTP, "http://127.0.0.1:" + server.getAddress().getPort() + "/api",
                null, "Authorization", cifra.encrypt("t1", "Bearer segredo-123"), Clock.systemUTC().instant(), "ana"));
    }

    @AfterEach
    void descer() {
        server.stop(0);
    }

    private static void json(HttpExchange ex, int status, String corpo) throws IOException {
        byte[] b = corpo.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, b.length);
        ex.getResponseBody().write(b);
    }

    private HttpDatasetExecutor executor(boolean bloquear, String maxResposta) {
        InMemoryTenantSettingStore store = new InMemoryTenantSettingStore();
        Clock relogio = Clock.systemUTC();
        InstallationSettings inst = InstallationSettings.from(Map.of("settings.cache-ttl", "0s",
                "security.block-private-hosts", String.valueOf(bloquear), "http.max-response-size", maxResposta));
        store.save("t1", "http.allowed-hosts", "[\"127.0.0.1\"]", "root", relogio.instant());
        TenantSettings cfg = new TenantSettings(new DefaultSettingsProvider(store, inst, relogio), inst,
                new RolePermissionEvaluator(), new RecordingAuditSink(), relogio, List.of());
        return new HttpDatasetExecutor(conexoes, cifra, new OutboundPolicy(cfg, HostResolver.SYSTEM), cfg);
    }

    private static DatasetDefinition def(String definition) {
        return DatasetDefinitions.parse(JSON.readTree("""
                {"key": "erp.vendas", "name": "Vendas", "type": "http", "connection": "erp.api",
                 "scope": {"tenant": "required", "user": "by-attribute", "attribute": "vendedorId"},
                 "params": [{"name": "periodo", "type": "dateRange", "required": true},
                            {"name": "busca", "type": "string"}],
                 "definition": %s}""".formatted(definition)), false, null);
    }

    private static DatasetQuery query(Map<String, Object> params) {
        return new DatasetQuery("erp.vendas", params, 100, Duration.ofSeconds(2), "d1", "w1");
    }

    private static final Map<String, Object> PERIODO = Map.of("periodo",
            new DateRange(LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-30")), "busca", "Ana Prado & cia");

    // Cenário: Host permitido — chama, aplica resultPath e devolve as linhas mapeadas.
    @Test
    void getComVariaveisEscopoSegredoEMapeamento() {
        resposta = ex -> json(ex, 200, """
                {"data": {"items": [{"vendedor": {"nome": "Ana Prado"}, "valor": 184320.5},
                                    {"vendedor": {"nome": "Bruno"}, "valor": 171905}]}}""");
        DatasetResult r = executor(false, "5MB").execute(def("""
                {"path": "/vendas?inicio={{periodo.inicio}}&fim={{periodo.fim}}&q={{busca}}&t={{tenantId}}&v={{scope.vendedorId}}",
                 "headers": {"X-Usuario": "{{userId}}"},
                 "resultPath": "$.data.items[*]", "fields": {"vendedor": "$.vendedor.nome", "total": "$.valor"}}"""),
                query(PERIODO), escopo, binding);

        assertThat(r.rows()).containsExactly(Map.of("vendedor", "Ana Prado", "total", 184320.5), Map.of("vendedor", "Bruno", "total", 171905));
        assertThat(r.fields()).extracting(f -> f.field()).containsExactly("vendedor", "total");
        HttpExchange ex = ultima.get();
        assertThat(ex.getRequestURI().getRawPath()).isEqualTo("/api/vendas");
        assertThat(ex.getRequestURI().getRawQuery())
                .isEqualTo("inicio=2026-11-01&fim=2026-11-30&q=Ana%20Prado%20%26%20cia&t=t1&v=42");
        assertThat(ex.getRequestHeaders().getFirst("Authorization")).isEqualTo("Bearer segredo-123");
        assertThat(ex.getRequestHeaders().getFirst("X-Usuario")).isEqualTo("ana");
        assertThat(ex.getRequestMethod()).isEqualTo("GET");
    }

    @Test
    void postComCorpoTipadoESemMapeamento() {
        resposta = ex -> json(ex, 200, "{\"linhas\": [{\"equipe\": \"Norte\", \"meta\": 480000}]}");
        DatasetResult r = executor(false, "5MB").execute(def("""
                {"method": "POST", "path": "/consulta",
                 "body": {"tenant": "{{tenantId}}", "vendedor": "{{scope.vendedorId}}", "periodo": {"inicio": "{{periodo.inicio}}", "fim": "{{periodo.fim}}"}, "rotulo": "de {{periodo.inicio}}"},
                 "resultPath": "$.linhas"}"""), query(PERIODO), escopo, binding);

        assertThat(r.rows()).containsExactly(Map.of("equipe", "Norte", "meta", 480000));
        assertThat(JSON.readTree(corpoRecebido.get())).isEqualTo(JSON.readTree("""
                {"tenant": "t1", "vendedor": 42, "periodo": {"inicio": "2026-11-01", "fim": "2026-11-30"}, "rotulo": "de 2026-11-01"}"""));
        assertThat(ultima.get().getRequestHeaders().getFirst("Content-Type")).isEqualTo("application/json");
    }

    // Cenário: Redirecionamento para fora da lista — não segue e devolve erro.
    @Test
    void redirecionamentoNaoESeguido() {
        resposta = ex -> {
            ex.getResponseHeaders().add("Location", "http://169.254.169.254/latest/meta-data/");
            ex.sendResponseHeaders(302, -1);
        };
        assertThatThrownBy(() -> executor(false, "5MB").execute(def("{\"path\": \"/x?t={{tenantId}}&v={{scope.vendedorId}}\"}"),
                query(PERIODO), escopo, binding)).hasFieldOrPropertyWithValue("code", HttpDataException.REDIRECT);
    }

    // Cenário: Endereço privado — na execução, com o bloqueio ligado, a chamada não sai.
    @Test
    void enderecoPrivadoBloqueadoNaExecucao() {
        resposta = ex -> json(ex, 200, "[]");
        assertThatThrownBy(() -> executor(true, "5MB").execute(def("{\"path\": \"/x?t={{tenantId}}&v={{scope.vendedorId}}\"}"),
                query(PERIODO), escopo, binding)).hasFieldOrPropertyWithValue("code", OutboundException.PRIVATE_ADDRESS);
        assertThat(ultima.get()).isNull();
    }

    @Test
    void statusTipoTamanhoETempo() {
        String d = "{\"path\": \"/x?t={{tenantId}}&v={{scope.vendedorId}}\"}";
        resposta = ex -> json(ex, 500, "{\"erro\": \"interno\"}");
        assertThatThrownBy(() -> executor(false, "5MB").execute(def(d), query(PERIODO), escopo, binding))
                .hasFieldOrPropertyWithValue("code", HttpDataException.STATUS);
        resposta = ex -> {
            ex.getResponseHeaders().add("Content-Type", "text/html");
            ex.sendResponseHeaders(200, 2);
            ex.getResponseBody().write("ok".getBytes(StandardCharsets.UTF_8));
        };
        assertThatThrownBy(() -> executor(false, "5MB").execute(def(d), query(PERIODO), escopo, binding))
                .hasFieldOrPropertyWithValue("code", HttpDataException.NOT_JSON);
        resposta = ex -> json(ex, 200, "[" + "1,".repeat(2000) + "1]");
        assertThatThrownBy(() -> executor(false, "1KB").execute(def(d), query(PERIODO), escopo, binding))
                .hasFieldOrPropertyWithValue("code", HttpDataException.TOO_LARGE);
        resposta = ex -> {
            try {
                Thread.sleep(3000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            json(ex, 200, "[]");
        };
        assertThatThrownBy(() -> executor(false, "5MB").execute(def(d), query(PERIODO), escopo, binding))
                .hasFieldOrPropertyWithValue("code", DataQueryException.TIMEOUT);
    }

    @Test
    void conexaoQueNaoEHttp() {
        conexoes.save("t1", new StoredConnection("erp.api", ConnectionKind.JDBC, "jdbc:postgresql://h/db", "u", null, null,
                Clock.systemUTC().instant(), "ana"));
        assertThatThrownBy(() -> executor(false, "5MB").execute(def("{\"path\": \"/x?t={{tenantId}}&v={{scope.vendedorId}}\"}"),
                query(PERIODO), escopo, binding)).hasFieldOrPropertyWithValue("code", DataQueryException.CONNECTION_NOT_FOUND);
    }
}
