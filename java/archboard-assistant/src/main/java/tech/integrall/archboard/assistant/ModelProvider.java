package tech.integrall.archboard.assistant;

import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import tools.jackson.databind.node.ArrayNode;

/**
 * Provedor de modelo da implementação padrão do assistente (ADR-026, item 3). Uma chamada é um turno do modelo:
 * recebe a conversa e as ferramentas, devolve o texto (também em trechos, à medida que chega) e as chamadas de
 * ferramenta. Outros provedores entram como novas implementações, sem mudar o núcleo nem o designer.
 */
public interface ModelProvider {

    /**
     * Um turno do modelo.
     *
     * @param text      recebe os trechos de texto à medida que chegam
     * @param cancelled verdadeiro quando o designer fechou a conexão: o provedor para o quanto antes
     * @throws ModelProviderException falha do provedor (status, rede, resposta fora do formato)
     */
    Turn complete(Request request, Consumer<String> text, BooleanSupplier cancelled);

    /**
     * @param tools definições das ferramentas ({@code AssistantToolSpecs.definitions()})
     */
    record Request(String model, List<Message> messages, ArrayNode tools) {
        public Request {
            Objects.requireNonNull(model, "model");
            messages = List.copyOf(messages);
            Objects.requireNonNull(tools, "tools");
        }
    }

    /**
     * Mensagem da conversa com o modelo.
     *
     * @param role       {@code system}, {@code user}, {@code assistant} ou {@code tool}
     * @param toolCalls  chamadas pedidas pelo modelo (só em {@code assistant})
     * @param toolCallId a chamada que este resultado responde (só em {@code tool})
     */
    record Message(String role, String content, List<ToolCall> toolCalls, String toolCallId) {
        public Message {
            Objects.requireNonNull(role, "role");
            toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
        }

        public static Message system(String content) {
            return new Message("system", content, List.of(), null);
        }

        public static Message user(String content) {
            return new Message("user", content, List.of(), null);
        }

        public static Message assistant(String content, List<ToolCall> calls) {
            return new Message("assistant", content, calls, null);
        }

        public static Message tool(String callId, String content) {
            return new Message("tool", content, List.of(), callId);
        }
    }

    /** Chamada de ferramenta pedida pelo modelo; {@code arguments} é o JSON como o modelo mandou. */
    record ToolCall(String id, String name, String arguments) {
        public ToolCall {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(name, "name");
            arguments = arguments == null || arguments.isBlank() ? "{}" : arguments;
        }
    }

    /**
     * Resultado de um turno.
     *
     * @param totalTokens tokens do turno (entrada e saída) informados pelo provedor
     */
    record Turn(String text, List<ToolCall> toolCalls, int totalTokens, String finishReason) {
        public Turn {
            text = text == null ? "" : text;
            toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
        }
    }
}
