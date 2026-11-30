package tech.integrall.archboard.core.painel;

import java.util.Map;
import tech.integrall.archboard.core.erro.ArchBoardException;

/**
 * O rascunho mudou depois que o cliente o leu: a gravação com {@code If-Match} desatualizado é recusada
 * (ADR-023, gravação otimista). Resposta 409.
 */
public class DashboardConflictException extends ArchBoardException {

    public static final String CODE = "dashboard.conflict";

    public DashboardConflictException(String dashboardId) {
        super(CODE, Map.of("id", dashboardId));
    }
}
