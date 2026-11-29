package tech.integrall.archboard.archbase;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.archbase.security.persistence.UserEntity;
import br.com.archbase.security.service.ArchbaseSecurityService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import tech.integrall.archboard.core.contrato.PermissionEvaluatorContract;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.permissao.Action;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.ResourceRef;
import tech.integrall.archboard.core.permissao.ResourceType;

/** {@link ArchbasePermissionEvaluator}: o modelo de permissões do Archbase, com recursos {@code ARCHBOARD_*}. */
class ArchbasePermissionEvaluatorTest {

    private static final UserEntity ANA = Usuarios.usuario("u-ana", "aurora", "ana");

    /** O serviço do Archbase, com as permissões concedidas registradas como "ação recurso tenant". */
    static final class SegurancaDeTeste extends ArchbaseSecurityService {
        final List<String> perguntas = new ArrayList<>();
        final Set<String> concedidas;

        SegurancaDeTeste(Set<String> concedidas) {
            this.concedidas = concedidas;
        }

        @Override
        public boolean hasPermission(Authentication auth, String action, String resource, String tenantId,
                                     String companyId, String projectId) {
            String chave = action + " " + resource + " " + tenantId;
            perguntas.add(chave);
            return concedidas.contains(chave);
        }
    }

    private static final Scope ESCOPO_ANA = new Scope("aurora", "u-ana", Set.of(), Map.of());

    @Test
    void perguntaAoArchbaseComAcaoRecursoETenant() {
        SegurancaDeTeste seg = new SegurancaDeTeste(Set.of("PUBLISH ARCHBOARD_DASHBOARD aurora"));
        ArchbasePermissionEvaluator e = new ArchbasePermissionEvaluator(seg, () -> Optional.of(Usuarios.autenticado(ANA)));

        assertThat(e.can(ESCOPO_ANA, Action.PUBLISH, ResourceRef.of(ResourceType.DASHBOARD, "d1"))).isTrue();
        assertThat(e.can(ESCOPO_ANA, Action.EDIT, ResourceRef.of(ResourceType.DASHBOARD, "d1"))).isFalse();
        assertThat(seg.perguntas).containsExactly("PUBLISH ARCHBOARD_DASHBOARD aurora", "EDIT ARCHBOARD_DASHBOARD aurora");
    }

    @Test
    void naoRespondePorOutroUsuarioNemOutroTenantNemSemAutenticacao() {
        SegurancaDeTeste seg = new SegurancaDeTeste(Set.of("VIEW ARCHBOARD_DASHBOARD aurora", "VIEW ARCHBOARD_DASHBOARD boreal"));
        ArchbasePermissionEvaluator e = new ArchbasePermissionEvaluator(seg, () -> Optional.of(Usuarios.autenticado(ANA)));
        ResourceRef r = ResourceRef.collection(ResourceType.DASHBOARD);

        assertThat(e.can(new Scope("boreal", "u-ana", Set.of(), Map.of()), Action.VIEW, r)).isFalse();
        assertThat(e.can(new Scope("aurora", "u-outro", Set.of(), Map.of()), Action.VIEW, r)).isFalse();
        assertThat(new ArchbasePermissionEvaluator(seg, Optional::empty).can(ESCOPO_ANA, Action.VIEW, r)).isFalse();
        assertThat(seg.perguntas).isEmpty();
    }

    @Nested
    class Contrato extends PermissionEvaluatorContract {
        @Override
        protected PermissionEvaluator evaluator() {
            return new ArchbasePermissionEvaluator(new SegurancaDeTeste(Set.of("MANAGE_SETTINGS ARCHBOARD_SETTINGS aurora")),
                    () -> Optional.of(Usuarios.autenticado(ANA)));
        }

        @Override
        protected Scope tenantAdmin() {
            return ESCOPO_ANA;
        }
    }
}
