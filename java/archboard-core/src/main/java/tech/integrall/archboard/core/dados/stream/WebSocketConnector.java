package tech.integrall.archboard.core.dados.stream;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import tech.integrall.archboard.core.dados.conexao.ConnectionKind;
import tech.integrall.archboard.core.dados.conexao.StoredConnection;
import tech.integrall.archboard.core.dados.http.HttpDatasetExecutor;
import tech.integrall.archboard.core.dados.saida.OutboundPolicy;

/**
 * Conector WebSocket (ADR-025, item 1), com o cliente do JDK. Cada mensagem de texto completa vira uma mensagem
 * do stream; binário é ignorado. Antes de cada conexão, a política de saída; ao cair, reconecta com espera
 * crescente (1 s, 2 s, 4 s… até 30 s) e avisa {@code RECONNECTING}.
 */
public final class WebSocketConnector implements StreamConnector {

    static final Duration ESPERA_MAXIMA = Duration.ofSeconds(30);

    private final OutboundPolicy outbound;
    private final ScheduledExecutorService scheduler;
    private final HttpClient client;
    private final Duration esperaInicial;

    public WebSocketConnector(OutboundPolicy outbound, ScheduledExecutorService scheduler) {
        this(outbound, scheduler, Duration.ofSeconds(1));
    }

    WebSocketConnector(OutboundPolicy outbound, ScheduledExecutorService scheduler, Duration esperaInicial) {
        this.outbound = Objects.requireNonNull(outbound, "outbound");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.client = HttpClient.newHttpClient();
        this.esperaInicial = esperaInicial;
    }

    @Override
    public ConnectionKind kind() {
        return ConnectionKind.WEBSOCKET;
    }

    @Override
    public Subscription subscribe(String tenantId, StoredConnection connection, String secret, StreamSpec spec, Listener listener) {
        Conexao c = new Conexao(tenantId, connection, secret, spec, listener);
        c.conectar();
        return c::fechar;
    }

    private final class Conexao implements WebSocket.Listener {
        private final String tenantId;
        private final StoredConnection connection;
        private final String secret;
        private final StreamSpec spec;
        private final Listener listener;
        private final ByteArrayOutputStream partes = new ByteArrayOutputStream();
        private volatile boolean fechada;
        private volatile WebSocket ws;
        private ScheduledFuture<?> proxima;
        private Duration espera = esperaInicial;

        Conexao(String tenantId, StoredConnection connection, String secret, StreamSpec spec, Listener listener) {
            this.tenantId = tenantId;
            this.connection = connection;
            this.secret = secret;
            this.spec = spec;
            this.listener = listener;
        }

        void conectar() {
            if (fechada) {
                return;
            }
            try {
                URI uri = HttpDatasetExecutor.uri(connection.url(), spec.path());
                outbound.check(tenantId, uri);
                WebSocket.Builder b = client.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(10));
                if (connection.secretName() != null && secret != null) {
                    b.header(connection.secretName(), secret);
                }
                b.buildAsync(uri, this).whenComplete((w, erro) -> {
                    if (erro != null) {
                        cair();
                    }
                });
            } catch (RuntimeException e) {
                // Política recusou ou URL inválida: tenta de novo mais tarde (a lista pode mudar).
                cair();
            }
        }

        @Override
        public void onOpen(WebSocket webSocket) {
            ws = webSocket;
            if (fechada) {
                webSocket.abort();
                return;
            }
            espera = esperaInicial;
            listener.onStatus(Status.CONNECTED);
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            byte[] b = data.toString().getBytes(StandardCharsets.UTF_8);
            partes.write(b, 0, b.length);
            if (last) {
                byte[] mensagem = partes.toByteArray();
                partes.reset();
                if (!fechada) {
                    listener.onMessage(mensagem);
                }
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket webSocket, java.nio.ByteBuffer data, boolean last) {
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            cair();
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            cair();
        }

        private synchronized void cair() {
            ws = null;
            partes.reset();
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
            WebSocket w = ws;
            if (w != null) {
                w.abort();
            }
        }
    }
}
