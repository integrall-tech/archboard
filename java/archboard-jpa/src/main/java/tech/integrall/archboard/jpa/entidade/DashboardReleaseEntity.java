package tech.integrall.archboard.jpa.entidade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Immutable
@Table(name = "dashboard_release")
@IdClass(TenantKey.class)
public class DashboardReleaseEntity {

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

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "datasets", nullable = false, columnDefinition = "text[]")
    public String[] datasets;

    @Column(name = "published_at", nullable = false)
    public Instant publishedAt;

    @Column(name = "published_by", nullable = false, length = 200)
    public String publishedBy;
}
