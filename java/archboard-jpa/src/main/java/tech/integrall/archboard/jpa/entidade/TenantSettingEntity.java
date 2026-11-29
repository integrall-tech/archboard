package tech.integrall.archboard.jpa.entidade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import org.hibernate.annotations.ColumnTransformer;

@Entity
@Table(name = "tenant_setting")
@IdClass(TenantSettingEntity.Key.class)
public class TenantSettingEntity {

    /** Chave (tenant_id, key). */
    public static class Key implements Serializable {
        private String tenantId;
        private String key;

        protected Key() {
        }

        public Key(String tenantId, String key) {
            this.tenantId = tenantId;
            this.key = key;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && Objects.equals(tenantId, k.tenantId) && Objects.equals(key, k.key);
        }

        @Override
        public int hashCode() {
            return Objects.hash(tenantId, key);
        }
    }

    @Id
    @Column(name = "tenant_id", nullable = false, length = 100)
    public String tenantId;

    @Id
    @Column(name = "key", nullable = false, length = 200)
    public String key;

    @ColumnTransformer(write = "?::jsonb")
    @Column(name = "value", nullable = false, columnDefinition = "jsonb")
    public String value;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;

    @Column(name = "updated_by", nullable = false, length = 200)
    public String updatedBy;
}
