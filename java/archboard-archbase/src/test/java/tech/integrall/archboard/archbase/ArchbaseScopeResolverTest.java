package tech.integrall.archboard.archbase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.archbase.security.persistence.UserEntity;
import br.com.archbase.security.spi.ArchbaseRoleResolver;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.contrato.ScopeResolverContract;
import tech.integrall.archboard.core.erro.TenantMismatchException;
import tech.integrall.archboard.core.erro.UnauthenticatedException;
import tech.integrall.archboard.core.escopo.RequestContext;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.escopo.ScopeResolver;

/** {@link ArchbaseScopeResolver}: escopo pelo usuário autenticado (ADR-003, revisão de 29/11/2026). */
class ArchbaseScopeResolverTest {

    private static final UserEntity ANA = Usuarios.usuario("u-ana", "aurora", "ana");
    private static final Map<String, UserEntity> USUARIOS = Map.of("ana", ANA);

    private static final ArchbaseRoleResolver PAPEIS = user -> Set.of("DASH_VIEWER", "VENDEDOR");
    private static final ArchbaseScopeAttributes CARTEIRA = (user, tenant) -> Map.of("vendedorId", "v1");

    private static ArchbaseScopeResolver resolver(String tenantDoContexto, Optional<ArchbaseRoleResolver> papeis) {
        return new ArchbaseScopeResolver(r -> Usuarios.pelaRequisicao(r, USUARIOS), () -> tenantDoContexto, papeis,
                List.of(CARTEIRA));
    }

    @Test
    void tenantUsuarioPapeisEAtributosVemDoArchbase() {
        Scope s = resolver(null, Optional.of(PAPEIS)).resolve(Usuarios.requisicao("ana", Map.of()));

        assertThat(s.tenantId()).isEqualTo("aurora");
        assertThat(s.userId()).isEqualTo("u-ana");
        assertThat(s.roles()).containsExactlyInAnyOrder("DASH_VIEWER", "VENDEDOR");
        assertThat(s.attributes()).containsEntry("vendedorId", "v1");
    }

    @Test
    void contextoDeTenantIgualAoDoUsuarioPassa() {
        assertThat(resolver("aurora", Optional.of(PAPEIS)).resolve(Usuarios.requisicao("ana", Map.of())).tenantId())
                .isEqualTo("aurora");
    }

    @Test
    void contextoDeTenantDivergenteERecusado() {
        assertThatThrownBy(() -> resolver("boreal", Optional.of(PAPEIS)).resolve(Usuarios.requisicao("ana", Map.of())))
                .isInstanceOf(TenantMismatchException.class);
    }

    @Test
    void semResolverDePapeisNenhumPapel() {
        assertThat(resolver(null, Optional.empty()).resolve(Usuarios.requisicao("ana", Map.of())).roles()).isEmpty();
    }

    @Test
    void usuarioSemTenantNaoAutentica() {
        UserEntity semTenant = Usuarios.usuario("u-x", null, "x");
        ArchbaseScopeResolver r = new ArchbaseScopeResolver(req -> Optional.of(Usuarios.autenticado(semTenant)),
                () -> null, Optional.empty(), List.of());

        assertThatThrownBy(() -> r.resolve(Usuarios.requisicao(null, Map.of()))).isInstanceOf(UnauthenticatedException.class);
    }

    @Nested
    class Contrato extends ScopeResolverContract {
        @Override
        protected ScopeResolver resolver() {
            return ArchbaseScopeResolverTest.resolver(null, Optional.of(PAPEIS));
        }

        @Override
        protected RequestContext authenticated() {
            return Usuarios.requisicao("ana", Map.of());
        }

        @Override
        protected RequestContext authenticatedWithSpoofingAttempt() {
            return Usuarios.requisicao("ana", Map.of("x-tenant-id", List.of("boreal"), "x-archboard-tenant", List.of("boreal")));
        }

        @Override
        protected RequestContext unauthenticated() {
            return Usuarios.requisicao(null, Map.of());
        }
    }
}
