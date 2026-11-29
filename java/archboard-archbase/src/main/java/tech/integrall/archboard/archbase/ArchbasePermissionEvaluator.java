package tech.integrall.archboard.archbase;

import br.com.archbase.security.persistence.UserEntity;
import br.com.archbase.security.service.ArchbaseSecurityService;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.security.core.Authentication;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.permissao.Action;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.ResourceRef;

/**
 * {@link PermissionEvaluator} pelo modelo de permissões do Archbase (ADR-003, revisão de 29/11/2026): a
 * ação do ArchBoard é a ação do Archbase sobre o recurso {@code ARCHBOARD_<TIPO>}, no tenant do escopo.
 *
 * <p>Só responde pelo usuário autenticado da requisição: escopo de outro usuário ou de outro tenant é
 * negado, assim como requisição sem autenticação.
 */
public final class ArchbasePermissionEvaluator implements PermissionEvaluator {

    /** Prefixo dos recursos do ArchBoard no catálogo de permissões do Archbase. */
    public static final String RESOURCE_PREFIX = "ARCHBOARD_";

    private final ArchbaseSecurityService security;
    private final Supplier<Optional<Authentication>> authentication;

    public ArchbasePermissionEvaluator(ArchbaseSecurityService security) {
        this(security, ArchbaseAuthentication::current);
    }

    ArchbasePermissionEvaluator(ArchbaseSecurityService security, Supplier<Optional<Authentication>> authentication) {
        this.security = security;
        this.authentication = authentication;
    }

    public static String resourceName(ResourceRef resource) {
        return RESOURCE_PREFIX + resource.type().name();
    }

    @Override
    public boolean can(Scope scope, Action action, ResourceRef resource) {
        Optional<Authentication> auth = authentication.get();
        Optional<UserEntity> user = auth.flatMap(ArchbaseAuthentication::user);
        if (user.isEmpty() || !scope.userId().equals(user.get().getId())
                || !scope.tenantId().equals(user.get().getTenantId())) {
            return false;
        }
        return security.hasPermission(auth.get(), action.name(), resourceName(resource), scope.tenantId(), null, null);
    }
}
