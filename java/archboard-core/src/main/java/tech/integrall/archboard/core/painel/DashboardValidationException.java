package tech.integrall.archboard.core.painel;

import java.util.List;
import java.util.Map;
import tech.integrall.archboard.core.erro.InvalidDocumentException;

/**
 * Painel recusado. A camada REST traduz para 422 com as violações (dashboard-model, cenário "Painel
 * inválido é recusado").
 */
public class DashboardValidationException extends InvalidDocumentException {

    /** Código estável do problema, para o {@code problem+json}. */
    public static final String CODE = "dashboard.invalid";

    public DashboardValidationException(List<Violation> violations) {
        super(CODE, Map.of(), violations);
    }
}
