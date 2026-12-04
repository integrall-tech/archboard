package tech.integrall.archboard.jpa.entidade;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;

/** Template do tenant (RFC-004, seção 4), na tabela {@code dashboard_template}. A miniatura só é lida quando pedida. */
@Entity
@Table(name = "dashboard_template")
@IdClass(TenantKey.class)
public class DashboardTemplateEntity {

    @Id
    @Column(name = "tenant_id", nullable = false, length = 100)
    public String tenantId;

    @Id
    @Column(name = "id", nullable = false, length = 100)
    public String id;

    @Column(name = "name", nullable = false, length = 100)
    public String name;

    @Column(name = "category", length = 100)
    public String category;

    @Column(name = "document", nullable = false, columnDefinition = "text")
    public String document;

    @Basic(fetch = FetchType.LAZY)
    @Column(name = "thumbnail", columnDefinition = "bytea")
    public byte[] thumbnail;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "created_by", length = 200)
    public String createdBy;
}
