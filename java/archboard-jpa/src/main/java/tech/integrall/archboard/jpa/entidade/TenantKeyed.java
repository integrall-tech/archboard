package tech.integrall.archboard.jpa.entidade;

import java.io.Serializable;
import java.util.Objects;

/** Chave (tenant_id, key) das tabelas de dataset e conexão. */
public class TenantKeyed implements Serializable {

    private String tenantId;
    private String key;

    protected TenantKeyed() {
    }

    public TenantKeyed(String tenantId, String key) {
        this.tenantId = tenantId;
        this.key = key;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof TenantKeyed k && Objects.equals(tenantId, k.tenantId) && Objects.equals(key, k.key);
    }

    @Override
    public int hashCode() {
        return Objects.hash(tenantId, key);
    }
}
