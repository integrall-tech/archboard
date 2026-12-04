package tech.integrall.archboard.assistant;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Provedor por API de chat completions compatível com a da OpenAI, com chamada de ferramentas e streaming
 * (ADR-026, item 3). O padrão é o OpenRouter ({@code assistant.base-url}); serve a outros gateways e servidores que
 * falam o mesmo formato.
 *
 * <p>Do stream [confirmado: documentação de streaming do OpenRouter]: linhas {@code data:} com pedaços JSON,
 * comentários começados por {@code :} (ignorados) e {@code data: [DONE]} no fim; as chamadas de ferramenta chegam
 * em fragmentos, juntados pelo índice; o uso de tokens vem num pedaço próprio antes do {@code [DONE]}; erro no
 * meio do stream vem como pedaço com {@code error}.
 *
 * <p>A chave vai só no cabeçalho {@code Authorization} e não aparece em exceção nem em log.
 */
public final class OpenAiCompatibleProvider implements ModelProvider {

    /** Espera para abrir a conexão com o provedor. */
    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    /** Tempo máximo de um turno do modelo. */
    static final Duration TURN_TIMEOUT = Duration.ofMinutes(3);

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final URI endpoint;
    private final String apiKey;
    private final HttpClient http;

    /**
     * @param baseUrl {@code assistant.base-url}, por exemplo {@code https://openrouter.ai/api/v1}
     * @param apiKey  {@code assistant.api-key}
     */
    public OpenAiCompatibleProvider(String baseUrl, String apiKey) {
        this(baseUrl, apiKey, HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER).build());
    }

    OpenAiCompatibleProvider(String baseUrl, String apiKey, HttpClient http) {
        Objects.requireNonNull(baseUrl, "baseUrl");
        this.endpoint = URI.create(baseUrl.endsWith("/") ? baseUrl + "chat/completions" : baseUrl + "/chat/completions");
        this.apiKey = Objects.requireNonNull(apiKey, "apiKey");
        this.http = http;
    }

    @Override
    public Turn complete(Request request, Consumer<String> text, BooleanSupplier cancelled) {
        HttpRequest req = HttpRequest.newBuilder(endpoint)
                .timeout(TURN_TIMEOUT)
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .header("Accept", "text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body(request)), StandardCharsets.UTF_8))
                .build();
        HttpResponse<InputStream> res;
        try {
            res = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
        } catch (IOException e) {
            throw new ModelProviderException(ModelProviderException.UNREACHABLE, 0, e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ModelProviderException(ModelProviderException.UNREACHABLE, 0, "interrompido");
        }
        if (res.statusCode() / 100 != 2) {
            try (InputStream in = res.body()) {
                in.readNBytes(4096);
            } catch (IOException ignored) {
                // O status basta.
            }
            throw new ModelProviderException(ModelProviderException.STATUS, res.statusCode(), null);
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(res.body(), StandardCharsets.UTF_8))) {
            return read(reader, text, cancelled);
        } catch (IOException e) {
            throw new ModelProviderException(ModelProviderException.UNREACHABLE, 0, e.getClass().getSimpleName());
        }
    }

    /** Corpo da requisição: modelo, mensagens, ferramentas e streaming com uso de tokens. */
    static ObjectNode body(Request request) {
        ObjectNode body = JSON.createObjectNode();
        body.put("model", request.model());
        body.put("stream", true);
        body.putObject("stream_options").put("include_usage", true);
        ArrayNode messages = body.putArray("messages");
        for (Message m : request.messages()) {
            ObjectNode o = messages.addObject();
            o.put("role", m.role());
            if (m.content() != null) {
                o.put("content", m.content());
            } else {
                o.putNull("content");
            }
            if (!m.toolCalls().isEmpty()) {
                ArrayNode calls = o.putArray("tool_calls");
                for (ToolCall c : m.toolCalls()) {
                    ObjectNode call = calls.addObject();
                    call.put("id", c.id());
                    call.put("type", "function");
                    call.putObject("function").put("name", c.name()).put("arguments", c.arguments());
                }
            }
            if (m.toolCallId() != null) {
                o.put("tool_call_id", m.toolCallId());
            }
        }
        ArrayNode tools = body.putArray("tools");
        for (JsonNode spec : request.tools()) {
            ObjectNode fn = tools.addObject().put("type", "function").putObject("function");
            fn.put("name", spec.path("name").asString());
            fn.put("description", spec.path("description").asString(""));
            fn.set("parameters", spec.path("parameters").deepCopy());
        }
        return body;
    }

    /** Lê o stream SSE até {@code [DONE]} ou o fim. */
    static Turn read(BufferedReader reader, Consumer<String> text, BooleanSupplier cancelled) throws IOException {
        StringBuilder content = new StringBuilder();
        TreeMap<Integer, String[]> calls = new TreeMap<>();
        int tokens = 0;
        String finish = null;
        String line;
        while ((line = reader.readLine()) != null) {
            if (cancelled.getAsBoolean()) {
                break;
            }
            if (!line.startsWith("data:")) {
                continue;
            }
            String data = line.substring(5).trim();
            if (data.equals("[DONE]")) {
                break;
            }
            if (data.isEmpty()) {
                continue;
            }
            JsonNode chunk;
            try {
                chunk = JSON.readTree(data);
            } catch (JacksonException e) {
                throw new ModelProviderException(ModelProviderException.RESPONSE, 0, "pedaço fora de JSON");
            }
            if (chunk.has("error")) {
                throw new ModelProviderException(ModelProviderException.RESPONSE, chunk.path("error").path("code").asInt(0),
                        chunk.path("error").path("message").asString("erro no stream"));
            }
            JsonNode usage = chunk.path("usage");
            if (usage.path("total_tokens").isNumber()) {
                tokens = usage.path("total_tokens").asInt();
            }
            JsonNode choice = chunk.path("choices").path(0);
            if (choice.path("finish_reason").isString()) {
                finish = choice.path("finish_reason").asString();
            }
            JsonNode delta = choice.path("delta");
            if (delta.path("content").isString() && !delta.path("content").asString().isEmpty()) {
                String piece = delta.path("content").asString();
                content.append(piece);
                text.accept(piece);
            }
            for (JsonNode c : delta.path("tool_calls")) {
                int index = c.path("index").asInt(calls.size());
                // [id, nome, argumentos acumulados]
                String[] call = calls.computeIfAbsent(index, k -> new String[] {null, null, ""});
                if (c.path("id").isString()) {
                    call[0] = c.path("id").asString();
                }
                JsonNode fn = c.path("function");
                if (fn.path("name").isString()) {
                    call[1] = fn.path("name").asString();
                }
                if (fn.path("arguments").isString()) {
                    call[2] = call[2] + fn.path("arguments").asString();
                }
            }
        }
        List<ToolCall> toolCalls = new ArrayList<>();
        calls.forEach((index, c) -> {
            if (c[1] != null) {
                toolCalls.add(new ToolCall(c[0] == null ? "call-" + index : c[0], c[1], c[2]));
            }
        });
        return new Turn(content.toString(), toolCalls, tokens, finish);
    }
}
