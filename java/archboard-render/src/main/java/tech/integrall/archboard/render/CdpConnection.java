package tech.integrall.archboard.render;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Conexão com o protocolo de depuração do Chrome (CDP) pelo cliente WebSocket do JDK. Envia comandos com
 * {@code id} e espera a resposta com o mesmo {@code id}; os eventos são ignorados.
 */
final class CdpConnection implements AutoCloseable {

    /** Falha do protocolo: resposta com {@code error}, conexão perdida ou prazo vencido. */
    static final class CdpException extends Exception {
        private final boolean timeout;

        CdpException(String message, boolean timeout) {
            super(message);
            this.timeout = timeout;
        }

        boolean timeout() {
            return timeout;
        }
    }

    static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final WebSocket socket;
    private final Map<Integer, CompletableFuture<JsonNode>> pending = new ConcurrentHashMap<>();
    private final AtomicInteger ids = new AtomicInteger();

    private CdpConnection(WebSocket socket) {
        this.socket = socket;
    }

    static CdpConnection open(HttpClient http, URI endpoint, Duration timeout) throws CdpException {
        Listener listener = new Listener();
        try {
            WebSocket socket = http.newWebSocketBuilder().connectTimeout(timeout).buildAsync(endpoint, listener)
                    .get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            CdpConnection c = new CdpConnection(socket);
            listener.connection = c;
            return c;
        } catch (TimeoutException e) {
            throw new CdpException("conexão com o Chromium não abriu no prazo", true);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CdpException("interrompido", false);
        } catch (ExecutionException e) {
            throw new CdpException("conexão com o Chromium falhou: " + e.getCause(), false);
        }
    }

    /**
     * Envia um comando e espera a resposta até {@code deadline}.
     *
     * @param sessionId sessão do alvo (modo {@code flatten}), ou {@code null} para o navegador
     */
    JsonNode send(String sessionId, String method, ObjectNode params, Instant deadline) throws CdpException {
        int id = ids.incrementAndGet();
        ObjectNode msg = MAPPER.createObjectNode();
        msg.put("id", id);
        msg.put("method", method);
        msg.set("params", params == null ? MAPPER.createObjectNode() : params);
        if (sessionId != null) {
            msg.put("sessionId", sessionId);
        }
        CompletableFuture<JsonNode> answer = new CompletableFuture<>();
        pending.put(id, answer);
        try {
            synchronized (socket) {
                socket.sendText(MAPPER.writeValueAsString(msg), true).get(remaining(deadline), TimeUnit.MILLISECONDS);
            }
            JsonNode response = answer.get(remaining(deadline), TimeUnit.MILLISECONDS);
            if (response.has("error")) {
                throw new CdpException(method + ": " + response.get("error").path("message").asString(""), false);
            }
            return response.path("result");
        } catch (TimeoutException e) {
            throw new CdpException(method + " sem resposta no prazo", true);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CdpException("interrompido", false);
        } catch (ExecutionException e) {
            throw new CdpException(method + ": " + e.getCause(), false);
        } finally {
            pending.remove(id);
        }
    }

    static ObjectNode params() {
        return MAPPER.createObjectNode();
    }

    private static long remaining(Instant deadline) throws TimeoutException {
        long ms = Duration.between(Instant.now(), deadline).toMillis();
        if (ms <= 0) {
            throw new TimeoutException();
        }
        return ms;
    }

    private void receive(String text) {
        JsonNode msg;
        try {
            msg = MAPPER.readTree(text);
        } catch (RuntimeException e) {
            return;
        }
        JsonNode id = msg.get("id");
        if (id != null && id.isIntegralNumber()) {
            CompletableFuture<JsonNode> f = pending.get(id.asInt());
            if (f != null) {
                f.complete(msg);
            }
        }
    }

    private void fail(Throwable error) {
        pending.values().forEach(f -> f.completeExceptionally(error));
    }

    @Override
    public void close() {
        try {
            socket.sendClose(WebSocket.NORMAL_CLOSURE, "").get(2, TimeUnit.SECONDS);
        } catch (Exception e) {
            socket.abort();
        }
    }

    private static final class Listener implements WebSocket.Listener {
        private final StringBuilder buffer = new StringBuilder();
        private volatile CdpConnection connection;

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            buffer.append(data);
            if (last) {
                String text = buffer.toString();
                buffer.setLength(0);
                CdpConnection c = connection;
                if (c != null) {
                    c.receive(text);
                }
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            CdpConnection c = connection;
            if (c != null) {
                c.fail(new IllegalStateException("conexão fechada pelo Chromium"));
            }
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            CdpConnection c = connection;
            if (c != null) {
                c.fail(error);
            }
        }
    }
}
