package tech.integrall.archboard.jpa;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import tech.integrall.archboard.core.dados.catalogo.DatasetStore;
import tech.integrall.archboard.jpa.entidade.DatasetEntity;
import tech.integrall.archboard.jpa.entidade.PlatformDatasetEntity;
import tech.integrall.archboard.jpa.entidade.TenantKeyed;

/** {@link DatasetStore} padrão, nas tabelas {@code dataset} e {@code platform_dataset}. */
public final class JpaDatasetStore implements DatasetStore {

    private final ArchBoardPersistence persistence;

    public JpaDatasetStore(ArchBoardPersistence persistence) {
        this.persistence = persistence;
    }

    @Override
    public Optional<String> find(String tenantId, String key) {
        return persistence.inTransaction(em -> Optional.ofNullable(em.find(DatasetEntity.class, new TenantKeyed(tenantId, key)))
                .map(e -> e.definition));
    }

    @Override
    public List<String> list(String tenantId) {
        return persistence.inTransaction(em -> em.createQuery(
                        "select d.definition from DatasetEntity d where d.tenantId = :t order by d.key", String.class)
                .setParameter("t", tenantId).getResultList());
    }

    @Override
    public void save(String tenantId, String key, String definitionJson, String actor, Instant at) {
        persistence.runInTransaction(em -> {
            DatasetEntity e = em.find(DatasetEntity.class, new TenantKeyed(tenantId, key));
            boolean novo = e == null;
            if (novo) {
                e = new DatasetEntity();
                e.tenantId = tenantId;
                e.key = key;
            }
            e.definition = definitionJson;
            e.updatedAt = at;
            e.updatedBy = actor;
            if (novo) {
                em.persist(e);
            }
        });
    }

    @Override
    public boolean delete(String tenantId, String key) {
        return persistence.inTransaction(em -> em.createQuery(
                        "delete from DatasetEntity d where d.tenantId = :t and d.key = :k")
                .setParameter("t", tenantId).setParameter("k", key).executeUpdate() > 0);
    }

    @Override
    public Optional<String> findPlatform(String key) {
        return persistence.inTransaction(em -> Optional.ofNullable(em.find(PlatformDatasetEntity.class, key))
                .map(e -> e.definition));
    }

    @Override
    public List<String> listPlatform() {
        return persistence.inTransaction(em -> em.createQuery(
                "select d.definition from PlatformDatasetEntity d order by d.key", String.class).getResultList());
    }

    @Override
    public void savePlatform(String key, String definitionJson, String actor, Instant at) {
        persistence.runInTransaction(em -> {
            PlatformDatasetEntity e = em.find(PlatformDatasetEntity.class, key);
            boolean novo = e == null;
            if (novo) {
                e = new PlatformDatasetEntity();
                e.key = key;
            }
            e.definition = definitionJson;
            e.updatedAt = at;
            e.updatedBy = actor;
            if (novo) {
                em.persist(e);
            }
        });
    }

    @Override
    public boolean deletePlatform(String key) {
        return persistence.inTransaction(em -> em.createQuery("delete from PlatformDatasetEntity d where d.key = :k")
                .setParameter("k", key).executeUpdate() > 0);
    }
}
