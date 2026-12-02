package tech.integrall.archboard.mqtt;

import static org.assertj.core.api.Assertions.assertThat;

import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.HostConfig;
import com.github.dockerjava.api.model.PortBinding;
import com.github.dockerjava.api.model.Ports;
import com.hivemq.client.mqtt.MqttClient;
import com.hivemq.client.mqtt.mqtt3.Mqtt3BlockingClient;
import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.conexao.ConnectionKind;
import tech.integrall.archboard.core.dados.conexao.StoredConnection;
import tech.integrall.archboard.core.dados.saida.HostResolver;
import tech.integrall.archboard.core.dados.saida.OutboundPolicy;
import tech.integrall.archboard.core.dados.stream.StreamConnector;
import tech.integrall.archboard.core.dados.stream.StreamSpec;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;

/**
 * Conector MQTT contra um broker de verdade, HiveMQ CE em contêiner (tarefas 3.3 e 6.3). A porta do broker é
 * fixa, para o contêiner parar e voltar no mesmo endereço.
 */
class MqttConnectorTest {

    private static int porta;
    private static GenericContainer<?> broker;
    private static final ScheduledExecutorService AGENDA = Executors.newSingleThreadScheduledExecutor();

    @BeforeAll
    static void subir() throws IOException {
        try (ServerSocket s = new ServerSocket(0)) {
            porta = s.getLocalPort();
        }
        broker = new GenericContainer<>("hivemq/hivemq-ce:2025.5")
                .withExposedPorts(1883)
                .withCreateContainerCmdModifier(cmd -> cmd.withHostConfig(new HostConfig().withPortBindings(
                        new PortBinding(Ports.Binding.bindPort(porta), ExposedPort.tcp(1883)))))
                .waitingFor(Wait.forLogMessage(".*Started HiveMQ.*", 1).withStartupTimeout(Duration.ofMinutes(2)));
        broker.start();
    }

    @AfterAll
    static void descer() {
        AGENDA.shutdownNow();
        broker.stop();
    }

    /** Ouvinte que guarda mensagens e estados. */
    static final class Ouvinte implements StreamConnector.Listener {
        final BlockingQueue<String> mensagens = new LinkedBlockingQueue<>();
        final BlockingQueue<StreamConnector.Status> estados = new LinkedBlockingQueue<>();

        @Override
        public void onMessage(byte[] payload) {
            mensagens.add(new String(payload, StandardCharsets.UTF_8));
        }

        @Override
        public void onStatus(StreamConnector.Status status) {
            estados.add(status);
        }
    }

    private static MqttConnector conector(boolean bloquear) {
        InMemoryTenantSettingStore store = new InMemoryTenantSettingStore();
        Clock relogio = Clock.systemUTC();
        InstallationSettings inst = InstallationSettings.from(Map.of("settings.cache-ttl", "0s",
                "security.block-private-hosts", String.valueOf(bloquear)));
        store.save("t1", "http.allowed-hosts", "[\"" + broker.getHost() + "\"]", "root", relogio.instant());
        TenantSettings cfg = new TenantSettings(new DefaultSettingsProvider(store, inst, relogio), inst,
                new RolePermissionEvaluator(), new RecordingAuditSink(), relogio, List.of());
        return new MqttConnector(new OutboundPolicy(cfg, HostResolver.SYSTEM), AGENDA, Duration.ofMillis(200));
    }

    private static StoredConnection conexao() {
        return new StoredConnection("fabrica", ConnectionKind.MQTT, "tcp://" + broker.getHost() + ":" + porta, null, null, null,
                Clock.systemUTC().instant(), "ana");
    }

    private static void publicar(String topico, String json) {
        Mqtt3BlockingClient c = MqttClient.builder().useMqttVersion3().serverHost(broker.getHost()).serverPort(porta).buildBlocking();
        c.connect();
        c.publishWith().topic(topico).payload(json.getBytes(StandardCharsets.UTF_8)).send();
        c.disconnect();
    }

    private static final StreamSpec SPEC = new StreamSpec("pedidos/+/novos", null, false, 1, null, Map.of(), Map.of());

    @Test
    void assinaComCuringaERecebe() throws InterruptedException {
        Ouvinte o = new Ouvinte();
        StreamConnector.Subscription sub = conector(false).subscribe("t1", conexao(), null, SPEC, o);
        assertThat(o.estados.poll(20, TimeUnit.SECONDS)).isEqualTo(StreamConnector.Status.CONNECTED);
        publicar("pedidos/mga/novos", "{\"tenant\": \"t1\", \"total\": 3415}");
        publicar("pedidos/outro/cancelados", "{\"x\": 1}");
        assertThat(o.mensagens.poll(10, TimeUnit.SECONDS)).isEqualTo("{\"tenant\": \"t1\", \"total\": 3415}");
        assertThat(o.mensagens.poll(1, TimeUnit.SECONDS)).isNull();
        sub.close();
    }

    // Cenário 6.3: queda e retorno do broker.
    @Test
    void quedaERetornoDoBroker() throws InterruptedException {
        Ouvinte o = new Ouvinte();
        StreamConnector.Subscription sub = conector(false).subscribe("t1", conexao(), null, SPEC, o);
        assertThat(o.estados.poll(20, TimeUnit.SECONDS)).isEqualTo(StreamConnector.Status.CONNECTED);
        broker.getDockerClient().stopContainerCmd(broker.getContainerId()).exec();
        assertThat(o.estados.poll(30, TimeUnit.SECONDS)).isEqualTo(StreamConnector.Status.RECONNECTING);
        broker.getDockerClient().startContainerCmd(broker.getContainerId()).exec();
        // Volta sozinho e continua recebendo.
        StreamConnector.Status s;
        do {
            s = o.estados.poll(90, TimeUnit.SECONDS);
        } while (s == StreamConnector.Status.RECONNECTING);
        assertThat(s).isEqualTo(StreamConnector.Status.CONNECTED);
        publicar("pedidos/ldb/novos", "{\"total\": 1}");
        assertThat(o.mensagens.poll(10, TimeUnit.SECONDS)).isEqualTo("{\"total\": 1}");
        sub.close();
    }

    @Test
    void politicaDeSaidaBloqueiaBrokerLocal() throws InterruptedException {
        Ouvinte o = new Ouvinte();
        StreamConnector.Subscription sub = conector(true).subscribe("t1", conexao(), null, SPEC, o);
        assertThat(o.estados.poll(5, TimeUnit.SECONDS)).isEqualTo(StreamConnector.Status.RECONNECTING);
        assertThat(o.estados.poll(1, TimeUnit.SECONDS)).isNotEqualTo(StreamConnector.Status.CONNECTED);
        sub.close();
    }
}
