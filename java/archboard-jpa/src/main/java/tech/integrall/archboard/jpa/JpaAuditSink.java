package tech.integrall.archboard.jpa;

import java.util.UUID;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.jpa.entidade.AuditEventEntity;
import tools.jackson.databind.json.JsonMapper;

/** {@link AuditSink} padrão, na tabela {@code audit_event} (RFC-001, seção 3; tarefa 3.4). */
public final class JpaAuditSink implements AuditSink {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final ArchBoardPersistence persistence;

    public JpaAuditSink(ArchBoardPersistence persistence) {
        this.persistence = persistence;
    }

    @Override
    public void record(AuditEvent event) {
        String details = MAPPER.writeValueAsString(event.details());
        persistence.runInTransaction(em -> {
            AuditEventEntity e = new AuditEventEntity();
            e.tenantId = event.tenantId();
            e.id = UUID.randomUUID().toString();
            e.type = event.type();
            e.userId = event.userId();
            e.occurredAt = event.occurredAt();
            e.resourceType = event.resourceType();
            e.resourceId = event.resourceId();
            e.details = details;
            em.persist(e);
        });
    }
}
