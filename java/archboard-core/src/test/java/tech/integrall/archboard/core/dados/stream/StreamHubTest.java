package tech.integrall.archboard.core.dados.stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import org.junit.jupiter.api.AfterEach;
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
import tech.integrall.archboard.core.dados.execucao.ScopeBinding;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.seguranca.AesGcmSecretCipher;
import tools.jackson.databind.json.JsonMapper;

/** Ponte de tempo real (spec realtime-data; ADR-011 e adendo), com um conector falso no lugar do broker. */
class StreamHubTest {

    /** Conector falso: guarda as assinaturas abertas e deixa o teste publicar mensagens. */
    static final class Falso implements StreamConnector {
        final List<StreamConnector.Listener> abertas = new CopyOnWriteArrayList<>();
        final List<String> segredos = new CopyOnWriteArrayList<>();
        int fechadas;

        @Override
        public ConnectionKind kind() {
            return ConnectionKind.MQTT;
        }

        @Override
        public Subscription subscribe(String tenantId, StoredConnection connection, String secret, StreamSpec spec, Listener l) {
            abertas.add(l);
            segredos.add(secret);
            l.onStatus(Status.CONNECTED);
            return () -> {
                abertas.remove(l);
                fechadas++;
            };
        }

        void publicar(String json) {
            abertas.forEach(l -> l.onMessage(json.getBytes(StandardCharsets.UTF_8)));
        }
    }

    /** Relógio ajustável, para a janela de um segundo do limite de mensagens. */
    static final class Relogio extends Clock {
        volatile Instant agora = Instant.parse("2026-12-02T12:00:00.100Z");

        @Override
        public Instant instant() {
            return agora;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final Falso broker = new Falso();
    private final Relogio relogio = new Relogio();
    private final ScheduledExecutorService agenda = Executors.newSingleThreadScheduledExecutor();
    private final InMemoryTenantSettingStore parametros = new InMemoryTenantSettingStore();
    private final InMemoryConnectionStore conexoes = new InMemoryConnectionStore();
    private final AesGcmSecretCipher cifra = new AesGcmSecretCipher("k1:" + Base64.getEncoder().encodeToString(new byte[32]));
    private StreamHub hub;

    private StreamHub hub(String carencia) {
        InstallationSettings inst = InstallationSettings.from(Map.of("settings.cache-ttl", "0s", "stream.grace-period", carencia));
        TenantSettings cfg = new TenantSettings(new DefaultSettingsProvider(parametros, inst, relogio), inst,
                new RolePermissionEvaluator(), new RecordingAuditSink(), relogio, List.of());
        for (String t : List.of("t1", "t2")) {
            conexoes.save(t, new StoredConnection("fabrica", ConnectionKind.MQTT, "ssl://broker.exemplo.com:8883", "painel", null,
                    cifra.encrypt(t, "senha-" + t), relogio.instant(), "ana"));
        }
        hub = new StreamHub(List.of(broker), conexoes, cifra, cfg, relogio, agenda);
        return hub;
    }

    @AfterEach
    void fechar() {
        if (hub != null) {
            hub.close();
        }
        agenda.shutdownNow();
    }

    private static DatasetDefinition def(String mode, String extra) {
        return DatasetDefinitions.parse(JSON.readTree("""
                {"key": "pedidos.ao-vivo", "name": "Pedidos", "type": "stream", "connection": "fabrica",
                 "scope": {"tenant": "required"%s},
                 "definition": {"topic": "pedidos/+/novos", "mode": "%s", "window": 3, "tenantField": "$.tenant",
                                "attributeFields": {"vendedorId": "$.vendedor"}, "fields": {"pedidos": "$.total", "hora": "$.ts"}}}"""
                .formatted(extra, mode)), false, null);
    }

    private static final ScopeBinding T1 = new ScopeBinding("t1", "ana", null, null, false);

    /** Espectador que guarda os eventos. */
    static final class Tela implements StreamHub.Viewer {
        final List<StreamHub.Event> eventos = new ArrayList<>();

        @Override
        public synchronized void send(StreamHub.Event event) {
            eventos.add(event);
        }

        synchronized List<StreamHub.Event> dados() {
            return eventos.stream().filter(e -> e.type().equals("data")).toList();
        }

        @SuppressWarnings("unchecked")
        synchronized List<Object> totais() {
            return dados().stream().flatMap(e -> ((List<Map<String, Object>>) e.data().get("rows")).stream())
                    .map(r -> r.get("pedidos")).toList();
        }
    }

    // Cenário: Assinatura compartilhada — dez espectadores, uma assinatura no broker.
    @Test
    void dezEspectadoresUmaAssinatura() {
        hub("30s");
        List<Tela> telas = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            Tela t = new Tela();
            telas.add(t);
            hub.open("t1", def("replace", ""), T1, null, t);
        }
        assertThat(broker.abertas).hasSize(1);
        assertThat(broker.segredos).containsExactly("senha-t1");
        broker.publicar("{\"tenant\": \"t1\", \"total\": 3415, \"ts\": \"14:03\"}");
        assertThat(telas).allSatisfy(t -> assertThat(t.totais()).containsExactly(3415));
        // Outro tenant tem a assinatura dele.
        hub.open("t2", def("replace", ""), new ScopeBinding("t2", "bia", null, null, false), null, new Tela());
        assertThat(broker.abertas).hasSize(2);
    }

    // Cenário: Mensagem de outro tenant.
    @Test
    void mensagemDeOutroTenantNaoSai() {
        hub("30s");
        Tela t = new Tela();
        hub.open("t1", def("replace", ""), T1, null, t);
        broker.publicar("{\"tenant\": \"t2\", \"total\": 1}");
        broker.publicar("{\"total\": 2}");
        broker.publicar("{\"tenant\": \"t1\", \"total\": 3}");
        assertThat(t.totais()).containsExactly(3);
    }

    @Test
    void escopoPorAtributoEPapelDeBypass() {
        hub("30s");
        String porAtributo = ", \"user\": \"by-attribute\", \"attribute\": \"vendedorId\", \"bypassRoles\": [\"GESTOR\"]";
        Tela vendedor = new Tela();
        Tela gestor = new Tela();
        hub.open("t1", def("replace", porAtributo), new ScopeBinding("t1", "v", "vendedorId", 42, false), null, vendedor);
        hub.open("t1", def("replace", porAtributo), new ScopeBinding("t1", "g", "vendedorId", null, true), null, gestor);
        broker.publicar("{\"tenant\": \"t1\", \"vendedor\": 41, \"total\": 1}");
        broker.publicar("{\"tenant\": \"t1\", \"vendedor\": 42, \"total\": 2}");
        assertThat(vendedor.totais()).containsExactly(2);
        assertThat(gestor.totais()).containsExactly(1, 2);
    }

    // Cenário: Estado ao conectar — a última mensagem (replace) ou a janela (append), filtradas.
    @Test
    void estadoAoConectarEJanela() {
        hub("30s");
        hub.open("t1", def("append", ""), T1, null, new Tela());
        for (int i = 1; i <= 5; i++) {
            broker.publicar("{\"tenant\": \"t1\", \"total\": " + i + "}");
        }
        broker.publicar("{\"tenant\": \"t2\", \"total\": 99}");
        Tela nova = new Tela();
        hub.open("t1", def("append", ""), T1, null, nova);
        // Janela de 3: as três mais recentes do tenant (a de t2 ocupa lugar na janela, mas não sai).
        assertThat(nova.dados()).hasSize(1);
        assertThat(nova.dados().get(0).data().get("reset")).isEqualTo(true);
        assertThat(nova.totais()).containsExactly(4, 5);
        assertThat(nova.eventos.get(0).data()).containsEntry("state", "connected");
    }

    @Test
    void retomadaPorLastEventIdSemLacuna() {
        hub("30s");
        Tela primeira = new Tela();
        hub.open("t1", def("append", ""), T1, null, primeira);
        broker.publicar("{\"tenant\": \"t1\", \"total\": 1}");
        long ultimo = primeira.dados().get(0).id();
        broker.publicar("{\"tenant\": \"t1\", \"total\": 2}");
        broker.publicar("{\"tenant\": \"t1\", \"total\": 3}");
        Tela retomada = new Tela();
        hub.open("t1", def("append", ""), T1, ultimo, retomada);
        assertThat(retomada.totais()).containsExactly(2, 3);
        assertThat(retomada.dados()).allSatisfy(e -> assertThat(e.data().get("reset")).isEqualTo(false));
    }

    // Cenário: Sem espectadores — encerra depois da carência; quem volta antes reaproveita.
    @Test
    void encerraDepoisDaCarencia() throws InterruptedException {
        hub("150ms");
        StreamHub.Handle h = hub.open("t1", def("replace", ""), T1, null, new Tela());
        h.close();
        StreamHub.Handle volta = hub.open("t1", def("replace", ""), T1, null, new Tela());
        Thread.sleep(300);
        assertThat(broker.fechadas).isZero();
        volta.close();
        Thread.sleep(400);
        assertThat(broker.fechadas).isEqualTo(1);
        assertThat(hub.subscriptions()).isZero();
    }

    // Cenário: Assinaturas acima do limite.
    @Test
    void limiteDeAssinaturasPorTenant() {
        parametros.save("t1", "stream.max-subscriptions", "1", "root", relogio.instant());
        hub("30s");
        hub.open("t1", def("replace", ""), T1, null, new Tela());
        DatasetDefinition outro = DatasetDefinitions.parse(JSON.readTree("""
                {"key": "outro.stream", "name": "Outro", "type": "stream", "connection": "fabrica",
                 "scope": {"tenant": "required"}, "definition": {"topic": "x", "tenantField": "$.tenant"}}"""), false, null);
        assertThatThrownBy(() -> hub.open("t1", outro, T1, null, new Tela()))
                .hasFieldOrPropertyWithValue("code", StreamException.LIMIT_SUBSCRIPTIONS);
        // O mesmo dataset reaproveita a assinatura; outro tenant tem o próprio limite.
        hub.open("t1", def("replace", ""), T1, null, new Tela());
        hub.open("t2", outro, new ScopeBinding("t2", "b", null, null, false), null, new Tela());
    }

    // Cenário: Excesso de mensagens — entrega dentro do limite e sinaliza a amostragem.
    @Test
    void amostragemAcimaDoLimite() throws InterruptedException {
        parametros.save("t1", "stream.max-messages-per-second", "2", "root", relogio.instant());
        hub("30s");
        Tela t = new Tela();
        hub.open("t1", def("replace", ""), T1, null, t);
        for (int i = 1; i <= 6; i++) {
            broker.publicar("{\"tenant\": \"t1\", \"total\": " + i + "}");
        }
        // Duas no segundo; a mais recente das excedentes sai no segundo seguinte, marcada como amostra.
        assertThat(t.totais()).containsExactly(1, 2);
        assertThat(t.eventos).anySatisfy(e -> assertThat(e.data()).containsEntry("state", "limited"));
        relogio.agora = relogio.agora.plusSeconds(1);
        Thread.sleep(1100);
        assertThat(t.totais()).containsExactly(1, 2, 6);
        assertThat(t.dados().get(2).data().get("sampled")).isEqualTo(true);
    }

    @Test
    void semConectorDoProtocolo() {
        conexoes.save("t1", new StoredConnection("ws", ConnectionKind.WEBSOCKET, "wss://api.exemplo.com", null, null, null,
                relogio.instant(), "ana"));
        hub("30s");
        DatasetDefinition ws = DatasetDefinitions.parse(JSON.readTree("""
                {"key": "ws.x", "name": "WS", "type": "stream", "connection": "ws",
                 "scope": {"tenant": "required"}, "definition": {"path": "/eventos", "tenantField": "$.tenant"}}"""), false, null);
        assertThatThrownBy(() -> hub.open("t1", ws, T1, null, new Tela()))
                .hasFieldOrPropertyWithValue("code", StreamException.PROTOCOL_UNAVAILABLE);
    }
}
