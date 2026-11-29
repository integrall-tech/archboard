package tech.integrall.archboard.core.erro;

import java.util.List;
import java.util.Map;
import tech.integrall.archboard.core.painel.Violation;

/**
 * Documento recusado com a lista de violações por caminho JSON: painel, dataset ou publicação. A camada
 * REST responde 422 com as violações.
 */
public class InvalidDocumentException extends ArchBoardException {

    private final List<Violation> violations;

    public InvalidDocumentException(String code, Map<String, Object> params, List<Violation> violations) {
        super(code, params);
        if (violations == null || violations.isEmpty()) {
            throw new IllegalArgumentException("violations vazia");
        }
        this.violations = List.copyOf(violations);
    }

    public List<Violation> violations() {
        return violations;
    }
}
