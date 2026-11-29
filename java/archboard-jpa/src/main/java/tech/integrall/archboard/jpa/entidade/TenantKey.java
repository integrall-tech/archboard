package tech.integrall.archboard.jpa.entidade;

import java.io.Serializable;
import java.util.Objects;

/** Chave de toda tabela de tenant: (tenant_id, id). */
public class TenantKey implements Serializable {

    private String tenantId;
    private String id;

    protected TenantKey() {
    }

    public TenantKey(String tenantId, String id) {
        this.tenantId = tenantId;
        this.id = id;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof TenantKey k && Objects.equals(tenantId, k.tenantId) && Objects.equals(id, k.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(tenantId, id);
    }
}
