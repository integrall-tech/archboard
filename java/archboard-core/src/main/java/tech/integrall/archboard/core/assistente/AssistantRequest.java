package tech.integrall.archboard.core.assistente;

import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Uma mensagem do autor ao assistente.
 *
 * @param sessionId sessão da conversa
 * @param locale    idioma do autor, para a resposta (por exemplo {@code pt-BR})
 * @param model     modelo escolhido pelo tenant, entre os da instalação ({@code assistant.model})
 * @param history   mensagens anteriores da sessão, da mais antiga para a mais nova
 * @param message   o pedido
 * @param cancelled verdadeiro quando o designer fechou a conexão: a implementação para o quanto antes
 */
public record AssistantRequest(String sessionId, String locale, String model, List<Turn> history, String message,
                               BooleanSupplier cancelled) {

    public AssistantRequest {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(message, "message");
        history = history == null ? List.of() : List.copyOf(history);
        cancelled = cancelled == null ? () -> false : cancelled;
    }

    /** Uma fala da conversa: do autor ({@link #USER}) ou do assistente ({@link #ASSISTANT}). */
    public record Turn(String role, String text) {
        public static final String USER = "user";
        public static final String ASSISTANT = "assistant";

        public Turn {
            Objects.requireNonNull(role, "role");
            Objects.requireNonNull(text, "text");
        }
    }
}
