package tech.integrall.archboard.core.assistente;

/**
 * A mensagem passou do orçamento do tenant ({@code assistant.max-tokens-per-message} ou
 * {@code assistant.max-tool-calls}). A implementação do assistente deixa a exceção passar; o núcleo encerra a
 * mensagem com {@code error {code: "assistant.budget.exceeded"}} e o rascunho válido já proposto continua de pé.
 */
public final class AssistantBudgetExceededException extends RuntimeException {

    public static final String CODE = "assistant.budget.exceeded";

    private final String setting;

    public AssistantBudgetExceededException(String setting) {
        super(CODE + ": " + setting);
        this.setting = setting;
    }

    /** O parâmetro cujo limite foi passado. */
    public String setting() {
        return setting;
    }
}
