package tech.integrall.archboard.starter;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManagerFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.diagnostics.FailureAnalysis;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.SettingException;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettingStore;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.escopo.ScopeResolver;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;
import tech.integrall.archboard.core.painel.armazenamento.InMemoryDashboardStore;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.permissao.Roles;
import tech.integrall.archboard.jpa.ArchBoardPersistence;
import tech.integrall.archboard.jpa.JpaAuditSink;
import tech.integrall.archboard.jpa.JpaDashboardStore;

/** Tarefa 3.5: o starter monta o núcleo, aceita substituições e não sobe sem {@link ScopeResolver}. */
class ArchBoardAutoConfigurationTest {

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:15-alpine");

    private static final ScopeResolver ESCOPO_FIXO =
            request -> new Scope("tenant-a", "ana", Set.of(Roles.DASH_PUBLISHER), Map.of());

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ArchBoardAutoConfiguration.class));

    @AfterAll
    static void pararBanco() {
        POSTGRES.stop();
    }

    private static DataSource banco() {
        if (!POSTGRES.isRunning()) {
            POSTGRES.start();
        }
        PGSimpleDataSource ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        return ds;
    }

    @Test
    void naoSobeSemScopeResolver() {
        runner.withBean(DashboardStore.class, InMemoryDashboardStore::new)
                .withBean(AuditSink.class, RecordingAuditSink::new)
                .withBean(TenantSettingStore.class, InMemoryTenantSettingStore::new)
                .withBean(tech.integrall.archboard.core.dados.catalogo.DatasetStore.class, tech.integrall.archboard.core.dados.InMemoryDatasetStore::new)
                .withBean(tech.integrall.archboard.core.dados.conexao.ConnectionStore.class, tech.integrall.archboard.core.dados.InMemoryConnectionStore::new)
                .withBean(tech.integrall.archboard.core.dados.execucao.ConnectionRegistry.class, () -> (t, k) -> java.util.Optional.empty())
                .run(contexto -> {
                    assertThat(contexto).hasFailed();
                    assertThat(contexto.getStartupFailure()).rootCause().isInstanceOf(MissingScopeResolverException.class);
                });
    }

    @Test
    void falhaExplicaOQueFazer() {
        FailureAnalysis analise = new MissingScopeResolverFailureAnalyzer().analyze(new MissingScopeResolverException());

        assertThat(analise.getDescription()).contains("ScopeResolver");
        assertThat(analise.getAction()).contains("Registre um bean ScopeResolver");
    }

    @Test
    void comBancoUsaAsImplementacoesPadrao() {
        runner.withBean(ScopeResolver.class, () -> ESCOPO_FIXO)
                .withBean(DataSource.class, ArchBoardAutoConfigurationTest::banco)
                .run(contexto -> {
                    assertThat(contexto).hasNotFailed();
                    assertThat(contexto).getBean(DashboardStore.class).isInstanceOf(JpaDashboardStore.class);
                    assertThat(contexto).getBean(AuditSink.class).isInstanceOf(JpaAuditSink.class);
                    assertThat(contexto).getBean(PermissionEvaluator.class).isInstanceOf(RolePermissionEvaluator.class);
                    // A fábrica JPA do ArchBoard é privada: o hospedeiro continua com a dele.
                    assertThat(contexto).doesNotHaveBean(EntityManagerFactory.class);

                    DashboardService servico = contexto.getBean(DashboardService.class);
                    Scope escopo = ESCOPO_FIXO.resolve(null);
                    var painel = servico.create(escopo, Files.readString(
                            Path.of("../../schema/exemplos/validos/vendas-do-mes.json")));
                    assertThat(servico.get(escopo, painel.id()).name()).isEqualTo("Vendas do mês");
                });
    }

    @Test
    void schemaVemDoParametroDeInstalacao() {
        runner.withBean(ScopeResolver.class, () -> ESCOPO_FIXO)
                .withBean(DataSource.class, ArchBoardAutoConfigurationTest::banco)
                .withPropertyValues("archboard.schema=archboard_starter")
                .run(contexto -> {
                    assertThat(contexto).hasNotFailed();
                    try (var c = contexto.getBean(DataSource.class).getConnection();
                         var rs = c.createStatement().executeQuery(
                                 "select count(*) from information_schema.tables where table_schema = 'archboard_starter'"
                                         + " and table_name = 'dashboard'")) {
                        rs.next();
                        assertThat(rs.getInt(1)).isEqualTo(1);
                    }
                });
    }

    @Test
    void hospedeiroSubstituiArmazenamentoAuditoriaEPermissoes() {
        PermissionEvaluator dele = (scope, action, resource) -> true;
        runner.withBean(ScopeResolver.class, () -> ESCOPO_FIXO)
                .withBean(DashboardStore.class, InMemoryDashboardStore::new)
                .withBean(AuditSink.class, RecordingAuditSink::new)
                .withBean(TenantSettingStore.class, InMemoryTenantSettingStore::new)
                .withBean(tech.integrall.archboard.core.dados.catalogo.DatasetStore.class, tech.integrall.archboard.core.dados.InMemoryDatasetStore::new)
                .withBean(tech.integrall.archboard.core.dados.conexao.ConnectionStore.class, tech.integrall.archboard.core.dados.InMemoryConnectionStore::new)
                .withBean(tech.integrall.archboard.core.dados.execucao.ConnectionRegistry.class, () -> (t, k) -> java.util.Optional.empty())
                .withBean(PermissionEvaluator.class, () -> dele)
                .run(contexto -> {
                    assertThat(contexto).hasNotFailed();
                    assertThat(contexto).getBean(DashboardStore.class).isInstanceOf(InMemoryDashboardStore.class);
                    assertThat(contexto).getBean(PermissionEvaluator.class).isSameAs(dele);
                    assertThat(contexto).doesNotHaveBean(ArchBoardPersistence.class);
                    assertThat(contexto).hasSingleBean(DashboardService.class);
                });
    }

    @Test
    void chaveDesconhecidaNaConfiguracaoImpedeASubida() {
        runner.withBean(ScopeResolver.class, () -> ESCOPO_FIXO)
                .withBean(DashboardStore.class, InMemoryDashboardStore::new)
                .withBean(AuditSink.class, RecordingAuditSink::new)
                .withBean(TenantSettingStore.class, InMemoryTenantSettingStore::new)
                .withBean(tech.integrall.archboard.core.dados.catalogo.DatasetStore.class, tech.integrall.archboard.core.dados.InMemoryDatasetStore::new)
                .withBean(tech.integrall.archboard.core.dados.conexao.ConnectionStore.class, tech.integrall.archboard.core.dados.InMemoryConnectionStore::new)
                .withBean(tech.integrall.archboard.core.dados.execucao.ConnectionRegistry.class, () -> (t, k) -> java.util.Optional.empty())
                .withPropertyValues("archboard.dados.maximo=10")
                .run(contexto -> {
                    assertThat(contexto).hasFailed();
                    assertThat(contexto.getStartupFailure()).rootCause().isInstanceOfSatisfying(SettingException.class,
                            e -> assertThat(e.params()).containsEntry("key", "dados.maximo"));
                });
    }

    @Test
    void padraoDeTenantEListaVemDaConfiguracao() {
        runner.withBean(ScopeResolver.class, () -> ESCOPO_FIXO)
                .withBean(DashboardStore.class, InMemoryDashboardStore::new)
                .withBean(AuditSink.class, RecordingAuditSink::new)
                .withBean(TenantSettingStore.class, InMemoryTenantSettingStore::new)
                .withBean(tech.integrall.archboard.core.dados.catalogo.DatasetStore.class, tech.integrall.archboard.core.dados.InMemoryDatasetStore::new)
                .withBean(tech.integrall.archboard.core.dados.conexao.ConnectionStore.class, tech.integrall.archboard.core.dados.InMemoryConnectionStore::new)
                .withBean(tech.integrall.archboard.core.dados.execucao.ConnectionRegistry.class, () -> (t, k) -> java.util.Optional.empty())
                .withPropertyValues("archboard.tenant-defaults.data.max-rows=2000",
                        "archboard.locales[0]=pt-BR", "archboard.locales[1]=es",
                        "archboard.tenant-defaults.datasets.allowed-types=sql,static")
                .run(contexto -> {
                    assertThat(contexto).hasNotFailed();
                    TenantSettings cfg = contexto.getBean(TenantSettings.class);
                    assertThat(cfg.get("t1", SettingsCatalog.DATA_MAX_ROWS)).isEqualTo(2000);
                    assertThat(cfg.get("t1", SettingsCatalog.LOCALES)).containsExactly("pt-BR", "es");
                    assertThat(cfg.get("t1", SettingsCatalog.DATASETS_ALLOWED_TYPES)).containsExactly("sql", "static");
                });
    }
}
