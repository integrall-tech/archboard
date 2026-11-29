package tech.integrall.archboard.jpa.entidade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "audit_event")
@IdClass(TenantKey.class)
public class AuditEventEntity {

    @Id
    @Column(name = "tenant_id", nullable = false, length = 100)
    public String tenantId;

    @Id
    @Column(name = "id", nullable = false, length = 100)
    public String id;

    @Column(name = "type", nullable = false, length = 100)
    public String type;

    @Column(name = "user_id", nullable = false, length = 200)
    public String userId;

    @Column(name = "occurred_at", nullable = false)
    public Instant occurredAt;

    @Column(name = "resource_type", length = 100)
    public String resourceType;

    @Column(name = "resource_id", length = 200)
    public String resourceId;

    /** JSON escrito pelo núcleo; a coluna é jsonb para consultas de auditoria. */
    @ColumnTransformer(write = "?::jsonb")
    @Column(name = "details", nullable = false, columnDefinition = "jsonb")
    public String details;
}
