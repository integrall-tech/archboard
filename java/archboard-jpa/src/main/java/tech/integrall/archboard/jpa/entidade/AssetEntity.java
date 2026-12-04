package tech.integrall.archboard.jpa.entidade;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;

/** Arquivo do tenant (RFC-003, seção 4), na tabela {@code asset}. O conteúdo só é lido quando pedido. */
@Entity
@Table(name = "asset")
@IdClass(TenantKey.class)
public class AssetEntity {

    @Id
    @Column(name = "tenant_id", nullable = false, length = 100)
    public String tenantId;

    @Id
    @Column(name = "id", nullable = false, length = 100)
    public String id;

    @Column(name = "name", nullable = false, length = 200)
    public String name;

    @Column(name = "media_type", nullable = false, length = 50)
    public String mediaType;

    @Column(name = "size", nullable = false)
    public long size;

    @Column(name = "sha256", nullable = false, length = 64, columnDefinition = "char(64)")
    public String sha256;

    @Basic(fetch = FetchType.LAZY)
    @Column(name = "content", nullable = false, columnDefinition = "bytea")
    public byte[] content;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "created_by", length = 200)
    public String createdBy;
}
