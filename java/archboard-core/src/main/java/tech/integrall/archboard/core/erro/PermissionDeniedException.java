package tech.integrall.archboard.core.erro;

import java.util.Map;

/** Escopo sem permissão para a ação: 403. */
public class PermissionDeniedException extends ArchBoardException {

    public PermissionDeniedException(String action, String resourceType) {
        super("permission.denied", Map.of("action", action, "type", resourceType));
    }
}
