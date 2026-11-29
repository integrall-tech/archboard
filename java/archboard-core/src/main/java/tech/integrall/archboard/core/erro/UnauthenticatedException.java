package tech.integrall.archboard.core.erro;

import java.util.Map;

/** Requisição sem identidade que o {@code ScopeResolver} reconheça: 401. */
public class UnauthenticatedException extends ArchBoardException {

    public UnauthenticatedException() {
        super("scope.unauthenticated", Map.of());
    }
}
