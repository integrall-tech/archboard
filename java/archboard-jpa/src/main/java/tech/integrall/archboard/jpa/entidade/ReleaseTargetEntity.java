package tech.integrall.archboard.jpa.entidade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "release_target")
@IdClass(TenantKey.class)
public class ReleaseTargetEntity {

    @Id
    @Column(name = "tenant_id", nullable = false, length = 100)
    public String tenantId;

    @Id
    @Column(name = "id", nullable = false, length = 100)
    public String id;

    @Column(name = "release_id", nullable = false, length = 100)
    public String releaseId;

    @Column(name = "slot", length = 200)
    public String slot;

    @Column(name = "role", length = 200)
    public String role;

    @Column(name = "user_id", length = 200)
    public String userId;
}
