package tech.integrall.archboard.archbase;

import br.com.archbase.security.audit.ArchbaseSecurityEventLogger;
import br.com.archbase.security.service.ArchbaseSecurityService;
import br.com.archbase.security.spi.ArchbaseRoleResolver;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import tech.integrall.archboard.core.escopo.ScopeResolver;
import tech.integrall.archboard.core.permissao.AccessDeniedListener;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;

/**
 * Liga os adaptadores do Archbase quando o hospedeiro o tem (ADR-003). Roda antes da autoconfiguração do
 * starter, para que os beans daqui substituam os padrões. O hospedeiro ainda pode trocar qualquer um.
 */
@AutoConfiguration(beforeName = "tech.integrall.archboard.starter.ArchBoardAutoConfiguration")
@ConditionalOnClass(ArchbaseSecurityService.class)
public class ArchbaseAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(ScopeResolver.class)
    ScopeResolver archBoardArchbaseScopeResolver(ObjectProvider<ArchbaseRoleResolver> roles,
                                                 ObjectProvider<ArchbaseScopeAttributes> attributes) {
        return new ArchbaseScopeResolver(Optional.ofNullable(roles.getIfUnique()), attributes.orderedStream().toList());
    }

    @Bean
    @ConditionalOnBean(ArchbaseSecurityService.class)
    @ConditionalOnMissingBean(PermissionEvaluator.class)
    PermissionEvaluator archBoardArchbasePermissionEvaluator(ArchbaseSecurityService security) {
        return new ArchbasePermissionEvaluator(security);
    }

    @Bean
    @ConditionalOnBean(ArchbaseSecurityEventLogger.class)
    AccessDeniedListener archBoardArchbaseAccessDeniedReporter(ArchbaseSecurityEventLogger logger) {
        return new ArchbaseAccessDeniedReporter(logger);
    }
}
