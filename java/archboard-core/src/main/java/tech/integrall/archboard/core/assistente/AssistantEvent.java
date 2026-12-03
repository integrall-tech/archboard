package tech.integrall.archboard.core.assistente;

import java.util.Objects;
import tools.jackson.databind.JsonNode;

/**
 * Evento da resposta do assistente ao designer, enviado por SSE (ADR-009, "Streaming"; RFC-004, seção 2.3).
 *
 * <p>O nome do evento SSE é {@link #type()}; o conteúdo são os campos do registro.
 */
public sealed interface AssistantEvent {

    /** Nome do evento SSE. */
    String type();

    /** Trecho da resposta em texto. */
    record Text(String delta) implements AssistantEvent {
        public Text {
            Objects.requireNonNull(delta, "delta");
        }

        @Override
        public String type() {
            return "text";
        }
    }

    /** Ferramenta em uso, sem argumentos nem resultado: o designer mostra só o nome e o estado. */
    record Tool(String name, String status) implements AssistantEvent {
        public static final String STARTED = "started";
        public static final String FINISHED = "finished";
        public static final String FAILED = "failed";

        public Tool {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(status, "status");
        }

        @Override
        public String type() {
            return "tool";
        }
    }

    /** Rascunho já validado pelo núcleo, para a camada de rascunho do designer. */
    record Draft(String draftId, String summary, JsonNode patch) implements AssistantEvent {
        public Draft {
            Objects.requireNonNull(draftId, "draftId");
            Objects.requireNonNull(patch, "patch");
        }

        @Override
        public String type() {
            return "draft";
        }
    }

    /** O agente pede um dado ao autor; a resposta chega na próxima mensagem. */
    record Question(String text) implements AssistantEvent {
        public Question {
            Objects.requireNonNull(text, "text");
        }

        @Override
        public String type() {
            return "question";
        }
    }

    /** Fim da mensagem, com o que ela consumiu. */
    record Done(int tokens, int toolCalls) implements AssistantEvent {
        @Override
        public String type() {
            return "done";
        }
    }

    /** Fim da mensagem com erro; {@code code} é estável e o designer o traduz. */
    record Error(String code) implements AssistantEvent {
        public Error {
            Objects.requireNonNull(code, "code");
        }

        @Override
        public String type() {
            return "error";
        }
    }
}
