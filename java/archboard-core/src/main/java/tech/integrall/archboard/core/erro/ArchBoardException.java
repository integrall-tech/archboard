package tech.integrall.archboard.core.erro;

import java.util.Map;

/**
 * Erro do núcleo com código estável e os valores que a mensagem cita. A camada REST traduz para
 * {@code application/problem+json} (RFC-001, seção 5); o texto vem dos resource bundles, não daqui.
 */
public abstract class ArchBoardException extends RuntimeException {

    private final String code;
    private final Map<String, Object> params;

    protected ArchBoardException(String code, Map<String, Object> params) {
        super(code + (params == null || params.isEmpty() ? "" : " " + params));
        this.code = code;
        this.params = params == null ? Map.of() : Map.copyOf(params);
    }

    public String code() {
        return code;
    }

    public Map<String, Object> params() {
        return params;
    }
}
