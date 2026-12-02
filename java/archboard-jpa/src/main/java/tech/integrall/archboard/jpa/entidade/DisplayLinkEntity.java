package tech.integrall.archboard.jpa.entidade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;

/** Link de exibição de telão (ADR-024), na tabela {@code display_link}. Só o hash do token. */
@Entity
@Table(name = "display_link")
@IdClass(TenantKey.class)
public class DisplayLinkEntity {

    @Id
    @Column(name = "tenant_id", nullable = false, length = 100)
    public String tenantId;

    @Id
    @Column(name = "id", nullable = false, length = 100)
    public String id;

    @Column(name = "dashboard_id", nullable = false, length = 100)
    public String dashboardId;

    @Column(name = "release_id", nullable = false, length = 100)
    public String releaseId;

    @Column(name = "name", nullable = false, length = 100)
    public String name;

    @Column(name = "token_hash", nullable = false, length = 64, columnDefinition = "char(64)")
    public String tokenHash;

    @Column(name = "attributes", nullable = false, columnDefinition = "text")
    public String attributes;

    @Column(name = "expires_at", nullable = false)
    public Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "created_by", nullable = false, length = 200)
    public String createdBy;

    @Column(name = "revoked_at")
    public Instant revokedAt;

    @Column(name = "revoked_by", length = 200)
    public String revokedBy;

    @Column(name = "last_used_at")
    public Instant lastUsedAt;
}
