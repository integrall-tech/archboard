package tech.integrall.archboard.jpa.entidade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "connection")
@IdClass(TenantKeyed.class)
public class ConnectionEntity {

    @Id
    @Column(name = "tenant_id", nullable = false, length = 100)
    public String tenantId;

    @Id
    @Column(name = "key", nullable = false, length = 100)
    public String key;

    @Column(name = "kind", nullable = false, length = 20)
    public String kind;

    @Column(name = "url", nullable = false, length = 2000)
    public String url;

    @Column(name = "username", length = 200)
    public String username;

    @Column(name = "secret_name", length = 100)
    public String secretName;

    @Column(name = "secret_key_id", length = 100)
    public String secretKeyId;

    @Column(name = "secret_ciphertext", columnDefinition = "text")
    public String secretCiphertext;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;

    @Column(name = "updated_by", nullable = false, length = 200)
    public String updatedBy;
}
