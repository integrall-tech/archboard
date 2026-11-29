package tech.integrall.archboard.jpa.entidade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "dashboard")
@IdClass(TenantKey.class)
public class DashboardEntity {

    @Id
    @Column(name = "tenant_id", nullable = false, updatable = false, length = 100)
    public String tenantId;

    @Id
    @Column(name = "id", nullable = false, updatable = false, length = 100)
    public String id;

    @Column(name = "name", nullable = false, columnDefinition = "text")
    public String name;

    @Column(name = "document", nullable = false, columnDefinition = "text")
    public String document;

    @Column(name = "created_at", nullable = false, updatable = false)
    public Instant createdAt;

    @Column(name = "created_by", nullable = false, updatable = false, length = 200)
    public String createdBy;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;

    @Column(name = "updated_by", nullable = false, length = 200)
    public String updatedBy;

    @Column(name = "active_release_id", length = 100)
    public String activeReleaseId;
}
