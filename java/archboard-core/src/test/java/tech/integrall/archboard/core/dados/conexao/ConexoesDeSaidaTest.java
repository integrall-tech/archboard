package tech.integrall.archboard.core.dados.conexao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import java.time.Clock;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.InMemoryConnectionStore;
import tech.integrall.archboard.core.dados.saida.OutboundException;
import tech.integrall.archboard.core.dados.saida.OutboundPolicy;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.permissao.Roles;
import tech.integrall.archboard.core.seguranca.AesGcmSecretCipher;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** ADR-025, item 3: conexões HTTP, WebSocket e MQTT, com segredo cifrado que nunca volta na API. */
class ConexoesDeSaidaTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final Clock relogio = Clock.systemUTC();
    private final InMemoryTenantSettingStore parametros = new InMemoryTenantSettingStore();
    private final InstallationSettings inst = InstallationSettings.from(Map.of("settings.cache-ttl", "0s"));
    private final TenantSettings cfg = new TenantSettings(new DefaultSettingsProvider(parametros, inst, relogio), inst,
            new RolePermissionEvaluator(), new RecordingAuditSink(), relogio, List.of());
    private final InMemoryConnectionStore store = new InMemoryConnectionStore();
    private final AesGcmSecretCipher cifra = new AesGcmSecretCipher("k1:" + Base64.getEncoder().encodeToString(new byte[32]));
    private final RecordingAuditSink auditoria = new RecordingAuditSink();
    private final ConnectionService servico = new ConnectionService(store, cifra,
            (url, u, p) -> { throw new java.sql.SQLException("sem banco", "08001"); },
            new RolePermissionEvaluator(), cfg, auditoria, relogio, List.of(),
            new OutboundPolicy(cfg, host -> switch (host) {
                case "api.exemplo.com", "broker.exemplo.com" -> List.of(InetAddress.getByName("200.160.2.3"));
                case "interno.exemplo.com" -> List.of(InetAddress.getByName("10.0.0.7"));
                default -> throw new java.net.UnknownHostException(host);
            }));
    private final Scope admin = new Scope("t1", "ana", Set.of(Roles.PLATFORM_ADMIN), Map.of());

    ConexoesDeSaidaTest() {
        parametros.save("t1", "http.allowed-hosts", "[\"api.exemplo.com\", \"broker.exemplo.com\", \"interno.exemplo.com\"]",
                "root", relogio.instant());
    }

    private static JsonNode json(String s) {
        return JSON.readTree(s);
    }

    // Cenário: Leitura de conexão — o segredo está definido, sem o valor.
    @Test
    void httpComCabecalhoSecretoQueNuncaVolta() {
        ConnectionView v = servico.save(admin, json("""
                {"key": "erp.api", "kind": "http", "url": "https://api.exemplo.com/v1",
                 "secretName": "Authorization", "secret": "Bearer segredo-123"}"""));
        assertThat(v.kind()).isEqualTo("http");
        assertThat(v.hasSecret()).isTrue();
        assertThat(v.secretName()).isEqualTo("Authorization");
        assertThat(JSON.writeValueAsString(servico.get(admin, "erp.api"))).doesNotContain("segredo-123");
        assertThat(JSON.writeValueAsString(servico.list(admin))).doesNotContain("segredo-123");
        assertThat(store.find("t1", "erp.api").orElseThrow().secret().ciphertext()).doesNotContain("segredo-123");
        assertThat(cifra.decrypt("t1", store.find("t1", "erp.api").orElseThrow().secret())).isEqualTo("Bearer segredo-123");
        assertThat(auditoria.events().toString()).doesNotContain("segredo-123");

        // Regravar sem segredo mantém o gravado.
        servico.save(admin, json("""
                {"key": "erp.api", "kind": "http", "url": "https://api.exemplo.com/v2", "secretName": "Authorization"}"""));
        assertThat(servico.get(admin, "erp.api").hasSecret()).isTrue();
    }

    @Test
    void mqttEWebsocket() {
        assertThat(servico.save(admin, json("""
                {"key": "fabrica", "kind": "mqtt", "url": "ssl://broker.exemplo.com:8883", "username": "painel", "secret": "s"}""")).url())
                .isEqualTo("ssl://broker.exemplo.com:8883");
        assertThat(servico.save(admin, json("""
                {"key": "ao-vivo", "kind": "websocket", "url": "wss://api.exemplo.com/eventos"}""")).hasSecret()).isFalse();
    }

    // Cenário: Broker em endereço privado.
    @Test
    void politicaDeSaidaNaGravacao() {
        assertThatThrownBy(() -> servico.save(admin, json("""
                {"key": "x", "kind": "mqtt", "url": "tcp://interno.exemplo.com:1883"}""")))
                .hasFieldOrPropertyWithValue("code", OutboundException.PRIVATE_ADDRESS);
        assertThatThrownBy(() -> servico.save(admin, json("""
                {"key": "x", "kind": "http", "url": "https://outro.exemplo.com"}""")))
                .hasFieldOrPropertyWithValue("code", OutboundException.HOST_NOT_ALLOWED);
        assertThat(store.find("t1", "x")).isEmpty();
    }

    @Test
    void urlEsquemaECabecalhoInvalidos() {
        // Esquema do outro tipo, credencial na URL, query na URL base.
        for (String corpo : List.of(
                "{\"key\": \"x\", \"kind\": \"http\", \"url\": \"wss://api.exemplo.com\"}",
                "{\"key\": \"x\", \"kind\": \"http\", \"url\": \"https://u:p@api.exemplo.com\"}",
                "{\"key\": \"x\", \"kind\": \"http\", \"url\": \"https://api.exemplo.com/v1?token=1\"}")) {
            assertThatThrownBy(() -> servico.save(admin, json(corpo)))
                    .hasFieldOrPropertyWithValue("code", OutboundException.INVALID_URL);
        }
        // Segredo de cabeçalho sem nome, nome inválido, tipo desconhecido.
        assertThatThrownBy(() -> servico.save(admin, json("""
                {"key": "x", "kind": "http", "url": "https://api.exemplo.com", "secret": "s"}""")))
                .hasFieldOrPropertyWithValue("code", ConnectionException.INVALID);
        assertThatThrownBy(() -> servico.save(admin, json("""
                {"key": "x", "kind": "http", "url": "https://api.exemplo.com", "secretName": "X Y", "secret": "s"}""")))
                .hasFieldOrPropertyWithValue("code", ConnectionException.INVALID);
        assertThatThrownBy(() -> servico.save(admin, json("{\"key\": \"x\", \"kind\": \"ftp\", \"url\": \"ftp://a\"}")))
                .hasFieldOrPropertyWithValue("code", ConnectionException.INVALID);
    }

    @Test
    void trocarDeTipoDescartaOSegredoGravado() {
        servico.save(admin, json("""
                {"key": "c", "kind": "mqtt", "url": "tcp://broker.exemplo.com:1883", "username": "u", "secret": "senha"}"""));
        servico.save(admin, json("""
                {"key": "c", "kind": "websocket", "url": "wss://broker.exemplo.com/ws"}"""));
        assertThat(servico.get(admin, "c").hasSecret()).isFalse();
    }

    @Test
    void corpoAntigoDeJdbcContinuaAceito() {
        // Sem banco no teste: chega à conferência da conexão, depois de aceitar o corpo antigo.
        assertThatThrownBy(() -> servico.save(admin, json("""
                {"key": "erp", "type": "sql", "jdbcUrl": "jdbc:postgresql://h/db", "username": "leitor", "password": "x"}""")))
                .hasFieldOrPropertyWithValue("code", ConnectionException.UNREACHABLE);
    }
}
