package tech.integrall.archboard.exemplo;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import tech.integrall.archboard.core.contrato.DatasetProviderContract;
import tech.integrall.archboard.core.contrato.ScopeResolverContract;
import tech.integrall.archboard.core.dados.execucao.DatasetProvider;
import tech.integrall.archboard.core.escopo.RequestContext;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.escopo.ScopeResolver;

/** As extensões do hospedeiro de exemplo passam nas suítes de contrato do núcleo (tarefa 7.1). */
class ContratosDoExemploTest {

    @Nested
    class Escopo extends ScopeResolverContract {
        @Override
        protected ScopeResolver resolver() {
            return new TokensFixosScopeResolver();
        }

        @Override
        protected RequestContext authenticated() {
            return new RequestContext("GET", "/x", Map.of("authorization", List.of("Bearer aurora-ana")), null);
        }

        @Override
        protected RequestContext authenticatedWithSpoofingAttempt() {
            return new RequestContext("GET", "/x?tenantId=boreal", Map.of(
                    "authorization", List.of("Bearer aurora-ana"),
                    "x-tenant-id", List.of("boreal"),
                    "x-archboard-tenant", List.of("boreal"),
                    "x-vendedor-id", List.of("v2")), null);
        }

        @Override
        protected RequestContext unauthenticated() {
            return new RequestContext("GET", "/x", Map.of("authorization", List.of("Bearer inventado")), null);
        }
    }

    @Nested
    class Metas extends DatasetProviderContract {
        @Override
        protected DatasetProvider provider() {
            try {
                return new MetasPorSupervisorProvider();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        protected Scope tenantA() {
            return new Scope("aurora", "gil", Set.of(), Map.of());
        }

        @Override
        protected Scope tenantB() {
            return new Scope("boreal", "gina", Set.of(), Map.of());
        }
    }
}
