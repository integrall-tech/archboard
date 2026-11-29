package tech.integrall.archboard.jpa;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import tech.integrall.archboard.core.configuracao.TenantSettingStore;
import tech.integrall.archboard.jpa.entidade.TenantSettingEntity;

/** {@link TenantSettingStore} padrão, na tabela {@code tenant_setting} (tarefa 5.2). */
public final class JpaTenantSettingStore implements TenantSettingStore {

    private final ArchBoardPersistence persistence;

    public JpaTenantSettingStore(ArchBoardPersistence persistence) {
        this.persistence = persistence;
    }

    @Override
    public Map<String, String> load(String tenantId) {
        return persistence.inTransaction(em -> {
            Map<String, String> values = new LinkedHashMap<>();
            em.createQuery("select s from TenantSettingEntity s where s.tenantId = :t order by s.key", TenantSettingEntity.class)
                    .setParameter("t", tenantId)
                    .getResultStream()
                    .forEach(s -> values.put(s.key, s.value));
            return values;
        });
    }

    @Override
    public void save(String tenantId, String key, String valueJson, String actor, Instant at) {
        persistence.runInTransaction(em -> {
            TenantSettingEntity e = em.find(TenantSettingEntity.class, new TenantSettingEntity.Key(tenantId, key));
            boolean novo = e == null;
            if (novo) {
                e = new TenantSettingEntity();
                e.tenantId = tenantId;
                e.key = key;
            }
            e.value = valueJson;
            e.updatedAt = at;
            e.updatedBy = actor;
            if (novo) {
                em.persist(e);
            }
        });
    }
}
