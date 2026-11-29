package tech.integrall.archboard.archbase;

import br.com.archbase.security.persistence.UserEntity;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Lê o usuário Archbase autenticado na requisição em curso. */
final class ArchbaseAuthentication {

    private ArchbaseAuthentication() {
    }

    static Optional<Authentication> current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.isAuthenticated() ? Optional.of(auth) : Optional.empty();
    }

    static Optional<UserEntity> user(Authentication auth) {
        return auth != null && auth.getPrincipal() instanceof UserEntity u ? Optional.of(u) : Optional.empty();
    }
}
