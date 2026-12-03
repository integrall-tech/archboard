package tech.integrall.archboard.assistant;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import tech.integrall.archboard.core.assistente.AssistantEvent;
import tech.integrall.archboard.core.assistente.AssistantEventSink;
import tech.integrall.archboard.core.assistente.AssistantRequest;
import tech.integrall.archboard.core.assistente.AssistantToolSpecs;
import tech.integrall.archboard.core.assistente.AssistantTools;
import tech.integrall.archboard.core.assistente.DesignAssistant;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;

/**
 * Implementação padrão do {@link DesignAssistant} (ADR-026): o laço de ferramentas sobre um {@link ModelProvider}.
 * Cada turno do modelo devolve texto (repassado ao designer à medida que chega) e chamadas de ferramenta, que vão às
 * {@link AssistantTools} do núcleo; os resultados voltam ao modelo no turno seguinte. Termina quando o modelo não pede
 * mais ferramentas, depois de {@code askUser}, com o designer fechado ou no limite de turnos. O orçamento do tenant
 * é das ferramentas: chamadas e tokens a mais lançam a exceção de orçamento, que passa adiante.
 */
public final class DefaultDesignAssistant implements DesignAssistant {

    /** Turnos do modelo por mensagem; o orçamento de chamadas e de tokens costuma encerrar antes. */
    static final int MAX_TURNS = 30;
    /** Sem uso informado pelo provedor, estima tokens por caracteres (cerca de 4 por token). */
    static final int CHARS_PER_TOKEN = 4;

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String PROMPT = load();
    private static final String PROMPT_VERSION = "sha256:" + sha256(PROMPT);

    private final ModelProvider provider;

    public DefaultDesignAssistant(ModelProvider provider) {
        this.provider = Objects.requireNonNull(provider, "provider");
    }

    @Override
    public String promptVersion() {
        return PROMPT_VERSION;
    }

    @Override
    public void respond(AssistantRequest request, AssistantTools tools, AssistantEventSink events) {
        if (request.model() == null) {
            throw new IllegalStateException("modelo não definido");
        }
        List<ModelProvider.Message> messages = new ArrayList<>();
        messages.add(ModelProvider.Message.system(PROMPT + "\nIdioma do autor: " + (request.locale() == null ? "pt-BR" : request.locale())));
        for (AssistantRequest.Turn t : request.history()) {
            messages.add(AssistantRequest.Turn.ASSISTANT.equals(t.role())
                    ? ModelProvider.Message.assistant(t.text(), List.of()) : ModelProvider.Message.user(t.text()));
        }
        messages.add(ModelProvider.Message.user(request.message()));
        ArrayNode specs = AssistantToolSpecs.definitions();
        int tokens = 0;
        for (int turn = 0; turn < MAX_TURNS && !request.cancelled().getAsBoolean(); turn++) {
            ModelProvider.Request call = new ModelProvider.Request(request.model(), messages, specs);
            ModelProvider.Turn result = provider.complete(call, delta -> events.emit(new AssistantEvent.Text(delta)), request.cancelled());
            tokens += result.totalTokens() > 0 ? result.totalTokens() : estimate(call, result);
            tools.reportTokens(tokens);
            if (result.toolCalls().isEmpty()) {
                return;
            }
            messages.add(ModelProvider.Message.assistant(result.text().isEmpty() ? null : result.text(), result.toolCalls()));
            boolean asked = false;
            for (ModelProvider.ToolCall c : result.toolCalls()) {
                if (request.cancelled().getAsBoolean()) {
                    return;
                }
                JsonNode output = tools.call(c.name(), arguments(c.arguments()));
                messages.add(ModelProvider.Message.tool(c.id(), JSON.writeValueAsString(output)));
                asked |= AssistantTools.ASK_USER.equals(c.name());
            }
            // Depois de perguntar, a resposta do autor chega na próxima mensagem.
            if (asked) {
                return;
            }
        }
    }

    /** Argumentos fora de JSON viram objeto vazio: a ferramenta responde "missing-argument" e o modelo corrige. */
    private static JsonNode arguments(String json) {
        try {
            JsonNode node = JSON.readTree(json);
            return node != null && node.isObject() ? node : JSON.createObjectNode();
        } catch (JacksonException e) {
            return JSON.createObjectNode();
        }
    }

    private static int estimate(ModelProvider.Request call, ModelProvider.Turn result) {
        long chars = result.text().length();
        for (ModelProvider.Message m : call.messages()) {
            chars += m.content() == null ? 0 : m.content().length();
        }
        for (ModelProvider.ToolCall c : result.toolCalls()) {
            chars += c.arguments().length();
        }
        return (int) Math.min(Integer.MAX_VALUE, chars / CHARS_PER_TOKEN + 1);
    }

    private static String load() {
        try (InputStream in = DefaultDesignAssistant.class.getResourceAsStream("sistema.md")) {
            if (in == null) {
                throw new IllegalStateException("sistema.md ausente");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
