package tech.integrall.archboard.jpa.entidade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "dashboard_version")
@IdClass(TenantKey.class)
public class DashboardVersionEntity {

    @Id
    @Column(name = "tenant_id", nullable = false, length = 100)
    public String tenantId;

    @Id
    @Column(name = "id", nullable = false, length = 100)
    public String id;

    @Column(name = "dashboard_id", nullable = false, length = 100)
    public String dashboardId;

    @Column(name = "number", nullable = false)
    public int number;

    @Column(name = "document", nullable = false, columnDefinition = "text")
    public String document;

    @Column(name = "label", columnDefinition = "text")
    public String label;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "created_by", nullable = false, length = 200)
    public String createdBy;
}
