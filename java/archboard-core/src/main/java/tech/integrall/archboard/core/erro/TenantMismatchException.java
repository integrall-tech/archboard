package tech.integrall.archboard.core.erro;

import java.util.Map;

/**
 * O tenant informado pelo contexto da requisição diverge do tenant do usuário autenticado. 403: o
 * núcleo nunca escolhe entre os dois (constituição, invariante de segurança 2).
 */
public class TenantMismatchException extends ArchBoardException {

    public static final String CODE = "scope.tenant-mismatch";

    public TenantMismatchException() {
        super(CODE, Map.of());
    }
}
