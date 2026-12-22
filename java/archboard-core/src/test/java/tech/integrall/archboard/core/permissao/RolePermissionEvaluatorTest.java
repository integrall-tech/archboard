package tech.integrall.archboard.core.permissao;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.escopo.Scope;

/** Tabela de papéis da RFC-001, seção 4. */
class RolePermissionEvaluatorTest {

    private final PermissionEvaluator avaliador = new RolePermissionEvaluator();

    private static Scope com(String... papeis) {
        return new Scope("t1", "u1", Set.of(papeis), Map.of());
    }

    private boolean pode(Scope s, Action a, ResourceType t) {
        return avaliador.can(s, a, ResourceRef.collection(t));
    }

    @Test
    void visualizadorSoVePublicacoes() {
        Scope s = com(Roles.DASH_VIEWER);
        assertThat(pode(s, Action.VIEW, ResourceType.RELEASE)).isTrue();
        assertThat(pode(s, Action.VIEW, ResourceType.DASHBOARD)).isFalse();
        assertThat(pode(s, Action.EDIT, ResourceType.DASHBOARD)).isFalse();
        assertThat(pode(s, Action.PUBLISH, ResourceType.DASHBOARD)).isFalse();
    }

    @Test
    void autorEditaMasNaoPublica() {
        Scope s = com(Roles.DASH_AUTHOR);
        assertThat(pode(s, Action.VIEW, ResourceType.DASHBOARD)).isTrue();
        assertThat(pode(s, Action.EDIT, ResourceType.DASHBOARD)).isTrue();
        assertThat(pode(s, Action.VIEW, ResourceType.DATASET)).isTrue();
        assertThat(pode(s, Action.PUBLISH, ResourceType.DASHBOARD)).isFalse();
        assertThat(pode(s, Action.MANAGE_DATASETS, ResourceType.DATASET)).isFalse();
    }

    @Test
    void publicadorPublica() {
        Scope s = com(Roles.DASH_PUBLISHER);
        assertThat(pode(s, Action.PUBLISH, ResourceType.DASHBOARD)).isTrue();
        assertThat(pode(s, Action.EDIT, ResourceType.DASHBOARD)).isTrue();
    }

    // Spec scheduled-delivery, "Rotas e permissão da agenda": só quem publica agenda (ADR-031, item 10).
    @Test
    void soPublicadorEAdministradorAgendamEnvio() {
        assertThat(pode(com(Roles.DASH_PUBLISHER), Action.SCHEDULE, ResourceType.DASHBOARD)).isTrue();
        assertThat(pode(com(Roles.DASH_ADMIN), Action.SCHEDULE, ResourceType.DASHBOARD)).isTrue();
        assertThat(pode(com(Roles.DASH_AUTHOR), Action.SCHEDULE, ResourceType.DASHBOARD)).isFalse();
        assertThat(pode(com(Roles.DASH_VIEWER), Action.SCHEDULE, ResourceType.DASHBOARD)).isFalse();
        assertThat(pode(com(Roles.DASH_PUBLISHER), Action.SCHEDULE, ResourceType.DATASET)).isFalse();
    }

    @Test
    void administradorDeDatasetsGereDatasetsEConexoes() {
        Scope s = com(Roles.DATASET_ADMIN);
        assertThat(pode(s, Action.MANAGE_DATASETS, ResourceType.DATASET)).isTrue();
        assertThat(pode(s, Action.MANAGE_DATASETS, ResourceType.CONNECTION)).isTrue();
        assertThat(pode(s, Action.EDIT, ResourceType.DASHBOARD)).isFalse();
    }

    @Test
    void administradorDoTenantFazTudoMenosAPlataforma() {
        Scope s = com(Roles.DASH_ADMIN);
        for (Action a : Action.values()) {
            if (a != Action.MANAGE_PLATFORM) {
                assertThat(pode(s, a, ResourceType.DASHBOARD)).as(a.name()).isTrue();
            }
        }
        assertThat(pode(s, Action.MANAGE_SETTINGS, ResourceType.SETTINGS)).isTrue();
        assertThat(pode(s, Action.MANAGE_PLATFORM, ResourceType.PLATFORM)).isFalse();
    }

    @Test
    void administradorDaPlataformaGerePlataformaEDatasets() {
        Scope s = com(Roles.PLATFORM_ADMIN);
        assertThat(pode(s, Action.MANAGE_PLATFORM, ResourceType.PLATFORM)).isTrue();
        assertThat(pode(s, Action.MANAGE_DATASETS, ResourceType.DATASET)).isTrue();
        assertThat(pode(s, Action.MANAGE_SETTINGS, ResourceType.SETTINGS)).isFalse();
    }

    @Test
    void semPapelNaoPodeNada() {
        Scope s = com();
        for (Action a : Action.values()) {
            for (ResourceType t : ResourceType.values()) {
                assertThat(pode(s, a, t)).as(a + " " + t).isFalse();
            }
        }
    }
}
