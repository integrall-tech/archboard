package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.erro.UnauthenticatedException;
import tech.integrall.archboard.core.escopo.RequestContext;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.escopo.ScopeResolver;

/**
 * Suíte de contrato do {@link ScopeResolver} (RFC-001, seção 3): o escopo vem da identidade que o
 * servidor confia, nunca de dica enviada pelo cliente (constituição, invariante de segurança 2).
 */
public abstract class ScopeResolverContract {

    protected abstract ScopeResolver resolver();

    /** Requisição de um usuário conhecido. */
    protected abstract RequestContext authenticated();

    /** A mesma requisição, mais cabeçalhos e parâmetros com que um cliente tentaria escolher o tenant. */
    protected abstract RequestContext authenticatedWithSpoofingAttempt();

    /** Requisição sem identidade reconhecível. */
    protected abstract RequestContext unauthenticated();

    @Test
    void resolveTenantEUsuario() {
        Scope s = resolver().resolve(authenticated());

        assertThat(s).isNotNull();
        assertThat(s.tenantId()).isNotBlank();
        assertThat(s.userId()).isNotBlank();
    }

    @Test
    void semIdentidadeRecusaENaoInventaEscopo() {
        assertThatThrownBy(() -> resolver().resolve(unauthenticated())).isInstanceOf(UnauthenticatedException.class);
    }

    @Test
    void ignoraTenantInformadoPeloCliente() {
        Scope normal = resolver().resolve(authenticated());
        Scope tentativa = resolver().resolve(authenticatedWithSpoofingAttempt());

        assertThat(tentativa.tenantId()).isEqualTo(normal.tenantId());
        assertThat(tentativa.userId()).isEqualTo(normal.userId());
        assertThat(tentativa.attributes()).isEqualTo(normal.attributes());
    }
}
