package tech.integrall.archboard.archbase;

import br.com.archbase.ddd.context.ArchbaseTenantContext;
import br.com.archbase.security.persistence.UserEntity;
import br.com.archbase.security.spi.ArchbaseRoleResolver;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import org.springframework.security.core.Authentication;
import tech.integrall.archboard.core.erro.TenantMismatchException;
import tech.integrall.archboard.core.erro.UnauthenticatedException;
import tech.integrall.archboard.core.escopo.RequestContext;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.escopo.ScopeResolver;

/**
 * {@link ScopeResolver} sobre o Archbase (ADR-003, revisão de 29/11/2026).
 *
 * <ul>
 *   <li>tenant e usuário vêm do {@link UserEntity} autenticado, nunca do cabeçalho {@code X-TENANT-ID};</li>
 *   <li>se o {@link ArchbaseTenantContext} estiver preenchido e divergir do usuário, a requisição é
 *       recusada: o núcleo nunca escolhe entre os dois;</li>
 *   <li>papéis pelo {@link ArchbaseRoleResolver} do hospedeiro; sem ele, nenhum, e tudo é negado;</li>
 *   <li>atributos de escopo pelos beans {@link ArchbaseScopeAttributes}.</li>
 * </ul>
 */
public final class ArchbaseScopeResolver implements ScopeResolver {

    private final Function<RequestContext, Optional<Authentication>> authentication;
    private final Supplier<String> tenantContext;
    private final Optional<ArchbaseRoleResolver> roles;
    private final List<ArchbaseScopeAttributes> attributes;

    public ArchbaseScopeResolver(Optional<ArchbaseRoleResolver> roles, List<ArchbaseScopeAttributes> attributes) {
        this(request -> ArchbaseAuthentication.current(), ArchbaseTenantContext::getTenantId, roles, attributes);
    }

    /** Para testes: de onde vêm a autenticação e o tenant do contexto. */
    ArchbaseScopeResolver(Function<RequestContext, Optional<Authentication>> authentication, Supplier<String> tenantContext,
                          Optional<ArchbaseRoleResolver> roles, List<ArchbaseScopeAttributes> attributes) {
        this.authentication = authentication;
        this.tenantContext = tenantContext;
        this.roles = roles;
        this.attributes = List.copyOf(attributes);
    }

    @Override
    public Scope resolve(RequestContext request) {
        UserEntity user = authentication.apply(request).flatMap(ArchbaseAuthentication::user)
                .orElseThrow(UnauthenticatedException::new);
        String tenantId = user.getTenantId();
        String userId = user.getId();
        if (tenantId == null || tenantId.isBlank() || userId == null || userId.isBlank()) {
            throw new UnauthenticatedException();
        }
        String fromContext = tenantContext.get();
        if (fromContext != null && !fromContext.isBlank() && !fromContext.equals(tenantId)) {
            throw new TenantMismatchException();
        }
        Set<String> resolvedRoles = roles.map(r -> r.resolveRoles(user)).orElse(Set.of());
        Map<String, Object> resolvedAttributes = new LinkedHashMap<>();
        for (ArchbaseScopeAttributes source : attributes) {
            source.attributes(user, tenantId).forEach(resolvedAttributes::putIfAbsent);
        }
        return new Scope(tenantId, userId, resolvedRoles == null ? Set.of() : resolvedRoles, resolvedAttributes);
    }
}
