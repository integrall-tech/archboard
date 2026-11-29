package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.permissao.Action;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.ResourceRef;
import tech.integrall.archboard.core.permissao.ResourceType;

/**
 * Suíte de contrato do {@link PermissionEvaluator}: responde a toda combinação sem exceção, dá a mesma
 * resposta para a mesma pergunta e nega tudo a quem não tem papel nenhum.
 */
public abstract class PermissionEvaluatorContract {

    protected abstract PermissionEvaluator evaluator();

    /** Escopo que o hospedeiro considera administrador do tenant. */
    protected abstract Scope tenantAdmin();

    @Test
    void respondeATodaCombinacaoDeFormaEstavel() {
        PermissionEvaluator e = evaluator();
        Scope s = tenantAdmin();
        for (Action a : Action.values()) {
            for (ResourceType t : ResourceType.values()) {
                ResourceRef r = ResourceRef.of(t, "x");
                assertThat(e.can(s, a, r)).isEqualTo(e.can(s, a, r));
                e.can(s, a, ResourceRef.collection(t));
            }
        }
    }

    @Test
    void semPapelNegaTudo() {
        PermissionEvaluator e = evaluator();
        Scope semPapel = new Scope("t1", "u", Set.of(), Map.of());
        for (Action a : Action.values()) {
            for (ResourceType t : ResourceType.values()) {
                assertThat(e.can(semPapel, a, ResourceRef.collection(t))).as(a + " " + t).isFalse();
            }
        }
    }

    @Test
    void administradorDoTenantAlteraParametros() {
        assertThat(evaluator().can(tenantAdmin(), Action.MANAGE_SETTINGS, ResourceRef.collection(ResourceType.SETTINGS))).isTrue();
    }
}
