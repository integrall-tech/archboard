package tech.integrall.archboard.mqtt;

import com.hivemq.client.mqtt.MqttClient;
import com.hivemq.client.mqtt.datatypes.MqttQos;
import com.hivemq.client.mqtt.mqtt3.Mqtt3AsyncClient;
import com.hivemq.client.mqtt.mqtt3.Mqtt3ClientBuilder;
import com.hivemq.client.mqtt.mqtt3.message.auth.Mqtt3SimpleAuth;
import com.hivemq.client.mqtt.mqtt3.message.connect.Mqtt3Connect;
import com.hivemq.client.mqtt.mqtt3.message.connect.Mqtt3ConnectBuilder;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import tech.integrall.archboard.core.dados.conexao.ConnectionKind;
import tech.integrall.archboard.core.dados.conexao.StoredConnection;
import tech.integrall.archboard.core.dados.saida.OutboundPolicy;
import tech.integrall.archboard.core.dados.stream.StreamConnector;
import tech.integrall.archboard.core.dados.stream.StreamSpec;

/**
 * Conector MQTT 3.1.1 dos datasets {@code stream} (ADR-025, item 2), com o HiveMQ MQTT Client. Assina o tópico
 * com QoS 0 e sessão limpa. Antes de cada conexão, a política de saída; ao cair, um cliente novo com espera
 * crescente (1 s, 2 s, 4 s… até 30 s). A reconexão automática do cliente fica desligada, porque ela não
 * passaria pela política.
 */
public final class MqttConnector implements StreamConnector {

    static final Duration ESPERA_MAXIMA = Duration.ofSeconds(30);

    private final OutboundPolicy outbound;
    private final ScheduledExecutorService scheduler;
    private final Duration esperaInicial;

    public MqttConnector(OutboundPolicy outbound, ScheduledExecutorService scheduler) {
        this(outbound, scheduler, Duration.ofSeconds(1));
    }

    MqttConnector(OutboundPolicy outbound, ScheduledExecutorService scheduler, Duration esperaInicial) {
        this.outbound = Objects.requireNonNull(outbound, "outbound");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.esperaInicial = esperaInicial;
    }

    @Override
    public ConnectionKind kind() {
        return ConnectionKind.MQTT;
    }

    @Override
    public Subscription subscribe(String tenantId, StoredConnection connection, String secret, StreamSpec spec, Listener listener) {
        Conexao c = new Conexao(tenantId, connection, secret, spec, listener);
        c.conectar();
        return c::fechar;
    }

    private final class Conexao {
        private final String tenantId;
        private final StoredConnection connection;
        private final String secret;
        private final StreamSpec spec;
        private final Listener listener;
        private volatile boolean fechada;
        private Mqtt3AsyncClient cliente;
        private ScheduledFuture<?> proxima;
        private Duration espera = esperaInicial;

        Conexao(String tenantId, StoredConnection connection, String secret, StreamSpec spec, Listener listener) {
            this.tenantId = tenantId;
            this.connection = connection;
            this.secret = secret;
            this.spec = spec;
            this.listener = listener;
        }

        synchronized void conectar() {
            if (fechada) {
                return;
            }
            Mqtt3AsyncClient c;
            try {
                URI uri = URI.create(connection.url());
                outbound.check(tenantId, uri);
                String esquema = uri.getScheme().toLowerCase(Locale.ROOT);
                boolean tls = esquema.equals("ssl") || esquema.equals("mqtts");
                Mqtt3ClientBuilder b = MqttClient.builder().useMqttVersion3()
                        .identifier("archboard-" + UUID.randomUUID())
                        .serverHost(uri.getHost())
                        .serverPort(uri.getPort() > 0 ? uri.getPort() : tls ? 8883 : 1883)
                        .addDisconnectedListener(ctx -> cair());
                if (tls) {
                    b = b.sslWithDefaultConfig();
                }
                c = b.buildAsync();
            } catch (RuntimeException e) {
                // Política recusou ou endereço inválido: tenta de novo mais tarde (a lista pode mudar).
                cairDepois();
                return;
            }
            cliente = c;
            Mqtt3ConnectBuilder conectar = Mqtt3Connect.builder().cleanSession(true).keepAlive(30);
            if (connection.username() != null) {
                conectar = conectar.simpleAuth(Mqtt3SimpleAuth.builder().username(connection.username())
                        .password(secret == null ? new byte[0] : secret.getBytes(StandardCharsets.UTF_8)).build());
            }
            c.connect(conectar.build())
                    .thenCompose(ack -> c.subscribeWith().topicFilter(spec.topic()).qos(MqttQos.AT_MOST_ONCE)
                            .callback(publicacao -> {
                                if (!fechada) {
                                    listener.onMessage(publicacao.getPayloadAsBytes());
                                }
                            }).send())
                    .whenComplete((ok, erro) -> {
                        if (erro == null && !fechada) {
                            synchronized (this) {
                                espera = esperaInicial;
                            }
                            listener.onStatus(Status.CONNECTED);
                        }
                    });
        }

        /** Chamado pelo cliente ao cair ou ao não conseguir conectar. */
        private void cair() {
            cairDepois();
        }

        private synchronized void cairDepois() {
            if (fechada || (proxima != null && !proxima.isDone())) {
                return;
            }
            listener.onStatus(Status.RECONNECTING);
            proxima = scheduler.schedule(this::conectar, espera.toMillis(), TimeUnit.MILLISECONDS);
            Duration dobro = espera.multipliedBy(2);
            espera = dobro.compareTo(ESPERA_MAXIMA) > 0 ? ESPERA_MAXIMA : dobro;
        }

        synchronized void fechar() {
            fechada = true;
            if (proxima != null) {
                proxima.cancel(false);
            }
            if (cliente != null) {
                cliente.disconnect();
            }
        }
    }
}
