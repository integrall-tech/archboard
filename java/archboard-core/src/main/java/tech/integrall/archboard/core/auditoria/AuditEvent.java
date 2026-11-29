package tech.integrall.archboard.core.auditoria;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;

/**
 * Evento de auditoria (RFC-002, seção 7).
 *
 * @param type         tipo estável, como {@code data.query} ou {@code dashboard.release.published}
 * @param tenantId     tenant do evento
 * @param userId       quem agiu
 * @param occurredAt   quando
 * @param resourceType tipo do recurso afetado, ou {@code null}
 * @param resourceId   identificador do recurso afetado, ou {@code null}
 * @param details      dados do evento; nunca segredos (constituição, invariante de segurança 4)
 */
public record AuditEvent(String type, String tenantId, String userId, Instant occurredAt,
                         String resourceType, String resourceId, Map<String, Object> details) {

    public AuditEvent {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        details = details == null ? Map.of() : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(details));
    }
}
