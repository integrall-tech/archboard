package tech.integrall.archboard.core.assistente;

import java.util.Map;
import tech.integrall.archboard.core.erro.ArchBoardException;

/** Recusa da API do assistente, com código estável (RFC-004, seção 2.3). */
public final class AssistantException extends ArchBoardException {

    /** O tenant desligou o assistente ({@code assistant.enabled}); 403. */
    public static final String DISABLED = "assistant.disabled";
    /** Não há assistente na instalação: sem bean do hospedeiro nem módulo com chave (ADR-026, item 5); 403. */
    public static final String UNAVAILABLE = "assistant.unavailable";
    /** O rascunho já recebeu decisão; 409. */
    public static final String DRAFT_DECIDED = "assistant.draft.decided";
    /** Mensagem vazia, longa demais ou decisão desconhecida; 400. */
    public static final String INVALID = "assistant.request.invalid";

    public AssistantException(String code, Map<String, Object> params) {
        super(code, params);
    }
}
