package tech.integrall.archboard.starter;

import java.time.Clock;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.SettingChangeListener;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.SettingsProvider;
import tech.integrall.archboard.core.configuracao.TenantSettingStore;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.escopo.ScopeResolver;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.jpa.ArchBoardPersistence;
import tech.integrall.archboard.jpa.JpaAuditSink;
import tech.integrall.archboard.jpa.JpaDashboardStore;
import tech.integrall.archboard.jpa.JpaTenantSettingStore;
import tech.integrall.archboard.rest.ArchBoardRestConfiguration;

/**
 * Autoconfiguração do modo embarcado (ADR-002; tarefas 3.5 e 5.x). Só monta as peças do núcleo: nenhuma
 * regra de negócio aqui.
 *
 * <p>Cada interface de extensão tem implementação padrão substituível por um bean do hospedeiro, exceto
 * o {@link ScopeResolver}, que o hospedeiro tem de fornecer.
 */
@AutoConfiguration(afterName = "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
public class ArchBoardAutoConfiguration {

    /** Marca de que o escopo está configurado. Sem {@link ScopeResolver}, o contexto não sobe. */
    public record ScopeResolverConfigured(ScopeResolver resolver) {
    }

    @Bean
    ScopeResolverConfigured archBoardScopeResolverConfigured(ObjectProvider<ScopeResolver> resolver) {
        ScopeResolver found = resolver.getIfUnique();
        if (found == null) {
            throw new MissingScopeResolverException();
        }
        return new ScopeResolverConfigured(found);
    }

    /** Parâmetros de instalação, lidos do catálogo; erro de configuração impede a subida. */
    @Bean
    InstallationSettings archBoardInstallationSettings(Environment environment) {
        return CatalogoDaInstalacao.ler(environment);
    }

    @Bean
    @ConditionalOnMissingBean
    PermissionEvaluator archBoardPermissionEvaluator() {
        return new RolePermissionEvaluator();
    }

    @Bean
    @ConditionalOnMissingBean
    DashboardFormat archBoardDashboardFormat() {
        return new DashboardFormat();
    }

    @Bean
    @ConditionalOnMissingBean
    SettingsProvider archBoardSettingsProvider(TenantSettingStore store, InstallationSettings installation,
                                               ObjectProvider<Clock> clock) {
        return new DefaultSettingsProvider(store, installation, clock.getIfAvailable(Clock::systemUTC));
    }

    @Bean
    @ConditionalOnMissingBean
    TenantSettings archBoardTenantSettings(SettingsProvider provider, InstallationSettings installation,
                                           PermissionEvaluator permissions, AuditSink audit,
                                           ObjectProvider<SettingChangeListener> listeners, ObjectProvider<Clock> clock) {
        return new TenantSettings(provider, installation, permissions, audit, clock.getIfAvailable(Clock::systemUTC),
                listeners.orderedStream().toList());
    }

    @Bean
    @ConditionalOnMissingBean
    DashboardService archBoardDashboardService(ScopeResolverConfigured scope, DashboardStore store,
                                               PermissionEvaluator permissions, AuditSink audit,
                                               DashboardFormat format, TenantSettings settings,
                                               ObjectProvider<Clock> clock) {
        return new DashboardService(store, permissions, audit, format, settings, clock.getIfAvailable(Clock::systemUTC));
    }

    /** Persistência padrão no PostgreSQL do hospedeiro, no schema do ArchBoard. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnBean(DataSource.class)
    static class JpaDefaults {

        @Bean(destroyMethod = "close")
        @ConditionalOnMissingBean
        ArchBoardPersistence archBoardPersistence(DataSource dataSource, InstallationSettings installation) {
            return new ArchBoardPersistence(dataSource, installation.get(SettingsCatalog.SCHEMA));
        }

        @Bean
        @ConditionalOnMissingBean
        DashboardStore archBoardDashboardStore(ArchBoardPersistence persistence) {
            return new JpaDashboardStore(persistence);
        }

        @Bean
        @ConditionalOnMissingBean
        AuditSink archBoardAuditSink(ArchBoardPersistence persistence) {
            return new JpaAuditSink(persistence);
        }

        @Bean
        @ConditionalOnMissingBean
        TenantSettingStore archBoardTenantSettingStore(ArchBoardPersistence persistence) {
            return new JpaTenantSettingStore(persistence);
        }
    }

    /** API REST, em aplicação web Servlet. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass(name = "org.springframework.web.servlet.DispatcherServlet")
    @Import(ArchBoardRestConfiguration.class)
    static class Rest {
    }
}
