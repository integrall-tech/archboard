package tech.integrall.archboard.assistant;

/**
 * Falha do provedor de modelo. A mensagem nunca traz a chave da API nem o corpo da requisição; o assistente
 * termina a mensagem com {@code error}, e o designer mostra um aviso genérico.
 */
public final class ModelProviderException extends RuntimeException {

    /** O provedor respondeu com status de erro (o status vai em {@link #status()}). */
    public static final String STATUS = "assistant.provider.status";
    /** Rede, tempo esgotado ou conexão interrompida. */
    public static final String UNREACHABLE = "assistant.provider.unreachable";
    /** Resposta fora do formato esperado, ou erro informado no meio do stream. */
    public static final String RESPONSE = "assistant.provider.response";

    private final String code;
    private final int status;

    public ModelProviderException(String code, int status, String detail) {
        super(code + (status > 0 ? " " + status : "") + (detail == null ? "" : ": " + detail));
        this.code = code;
        this.status = status;
    }

    public String code() {
        return code;
    }

    public int status() {
        return status;
    }
}
