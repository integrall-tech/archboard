package tech.integrall.archboard.core.painel;

import java.util.List;

/**
 * Painel recusado. A camada REST traduz para 422 com as violações (dashboard-model, cenário "Painel
 * inválido é recusado").
 */
public class DashboardValidationException extends RuntimeException {

    /** Código estável do problema, para o {@code problem+json}. */
    public static final String CODE = "dashboard.invalid";

    private final List<Violation> violations;

    public DashboardValidationException(List<Violation> violations) {
        super(CODE + " " + violations);
        if (violations == null || violations.isEmpty()) {
            throw new IllegalArgumentException("violations vazia");
        }
        this.violations = List.copyOf(violations);
    }

    public List<Violation> violations() {
        return violations;
    }
}
