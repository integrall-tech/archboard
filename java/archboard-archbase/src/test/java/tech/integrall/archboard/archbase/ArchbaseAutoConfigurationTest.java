package tech.integrall.archboard.archbase;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.TenantSettingStore;
import tech.integrall.archboard.core.dados.InMemoryConnectionStore;
import tech.integrall.archboard.core.dados.InMemoryDatasetStore;
import tech.integrall.archboard.core.dados.catalogo.DatasetStore;
import tech.integrall.archboard.core.dados.conexao.ConnectionStore;
import tech.integrall.archboard.core.dados.execucao.ConnectionRegistry;
import tech.integrall.archboard.core.escopo.ScopeResolver;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;
import tech.integrall.archboard.core.painel.armazenamento.InMemoryDashboardStore;
import tech.integrall.archboard.core.permissao.AccessDeniedListener;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.starter.ArchBoardAutoConfiguration;

/** Com o Archbase no hospedeiro, o starter usa os adaptadores daqui e sobe sem ScopeResolver próprio. */
class ArchbaseAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ArchbaseAutoConfiguration.class, ArchBoardAutoConfiguration.class))
            .withBean(DashboardStore.class, InMemoryDashboardStore::new)
            .withBean(AuditSink.class, RecordingAuditSink::new)
            .withBean(TenantSettingStore.class, InMemoryTenantSettingStore::new)
            .withBean(DatasetStore.class, InMemoryDatasetStore::new)
            .withBean(ConnectionStore.class, InMemoryConnectionStore::new)
            .withBean(ConnectionRegistry.class, () -> (t, k) -> Optional.empty());

    @Test
    void comOArchbaseOsAdaptadoresEntramNoLugarDosPadroes() {
        // Singletons prontos: o hospedeiro com Archbase já os tem montados, com os repositórios dele.
        runner.withInitializer(ctx -> {
                    ctx.getBeanFactory().registerSingleton("archbaseSecurityService",
                            new ArchbasePermissionEvaluatorTest.SegurancaDeTeste(Set.of()));
                    ctx.getBeanFactory().registerSingleton("archbaseSecurityEventLogger",
                            new ArchbaseAccessDeniedReporterTest.TrilhaDeTeste());
                })
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx).getBean(ScopeResolver.class).isInstanceOf(ArchbaseScopeResolver.class);
                    assertThat(ctx).getBean(PermissionEvaluator.class).isInstanceOf(ArchbasePermissionEvaluator.class);
                    assertThat(ctx).getBean(AccessDeniedListener.class).isInstanceOf(ArchbaseAccessDeniedReporter.class);
                });
    }

    @Test
    void semOServicoDeSegurancaFicaOAvaliadorPorPapeis() {
        runner.run(ctx -> {
            assertThat(ctx).hasNotFailed();
            assertThat(ctx).getBean(ScopeResolver.class).isInstanceOf(ArchbaseScopeResolver.class);
            assertThat(ctx).getBean(PermissionEvaluator.class)
                    .isInstanceOf(tech.integrall.archboard.core.permissao.RolePermissionEvaluator.class);
            assertThat(ctx).doesNotHaveBean(AccessDeniedListener.class);
        });
    }
}
