package tech.integrall.archboard.starter;

import java.time.Clock;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.escopo.ScopeResolver;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.jpa.ArchBoardPersistence;
import tech.integrall.archboard.jpa.JpaAuditSink;
import tech.integrall.archboard.jpa.JpaDashboardStore;

/**
 * Autoconfiguração do modo embarcado (ADR-002; tarefa 3.5). Só monta as peças do núcleo: nenhuma regra
 * de negócio aqui.
 *
 * <p>Cada interface de extensão tem implementação padrão substituível por um bean do hospedeiro, exceto
 * o {@link ScopeResolver}, que o hospedeiro tem de fornecer.
 */
@AutoConfiguration(afterName = "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
@EnableConfigurationProperties(ArchBoardProperties.class)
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
    DashboardService archBoardDashboardService(ScopeResolverConfigured scope, DashboardStore store,
                                               PermissionEvaluator permissions, AuditSink audit,
                                               DashboardFormat format, ObjectProvider<Clock> clock) {
        return new DashboardService(store, permissions, audit, format, clock.getIfAvailable(Clock::systemUTC));
    }

    /** Persistência padrão no PostgreSQL do hospedeiro, no schema do ArchBoard. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnBean(DataSource.class)
    static class JpaDefaults {

        @Bean(destroyMethod = "close")
        @ConditionalOnMissingBean
        ArchBoardPersistence archBoardPersistence(DataSource dataSource, ArchBoardProperties properties) {
            return new ArchBoardPersistence(dataSource, properties.getSchema());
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
    }
}
