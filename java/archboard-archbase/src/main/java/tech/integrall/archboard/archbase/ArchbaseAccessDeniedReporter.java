package tech.integrall.archboard.archbase;

import br.com.archbase.security.audit.ArchbaseSecurityEventLogger;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.security.core.Authentication;
import tech.integrall.archboard.core.permissao.AccessDeniedListener;

/**
 * Leva as recusas de permissão do ArchBoard à trilha de segurança do Archbase
 * ({@code ArchbaseSecurityEventLogger.acessoNegado}). O Archbase 3.4.4 não tem auditoria genérica; os
 * demais eventos do ArchBoard ficam no {@code AuditSink} padrão (ADR-003, revisão de 29/11/2026).
 */
public final class ArchbaseAccessDeniedReporter implements AccessDeniedListener {

    /** Portão informado à trilha do Archbase. */
    static final String GATE = "archboard";

    private final ArchbaseSecurityEventLogger logger;
    private final Supplier<Optional<Authentication>> authentication;

    public ArchbaseAccessDeniedReporter(ArchbaseSecurityEventLogger logger) {
        this(logger, ArchbaseAuthentication::current);
    }

    ArchbaseAccessDeniedReporter(ArchbaseSecurityEventLogger logger, Supplier<Optional<Authentication>> authentication) {
        this.logger = logger;
        this.authentication = authentication;
    }

    @Override
    public void denied(String path, String action, String resourceType) {
        String user = authentication.get().map(Authentication::getName).orElse(null);
        logger.acessoNegado(user, ArchbasePermissionEvaluator.RESOURCE_PREFIX + resourceType, action, GATE + " " + path);
    }
}
