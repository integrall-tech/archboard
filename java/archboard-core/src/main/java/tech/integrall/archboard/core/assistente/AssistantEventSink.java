package tech.integrall.archboard.core.assistente;

/** Destino dos eventos da resposta do assistente (SSE até o designer). */
@FunctionalInterface
public interface AssistantEventSink {

    void emit(AssistantEvent event);
}
