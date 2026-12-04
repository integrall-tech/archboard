package tech.integrall.archboard.jpa;

import java.util.List;
import java.util.Optional;
import tech.integrall.archboard.core.arquivos.AssetStore;
import tech.integrall.archboard.core.arquivos.StoredAsset;
import tech.integrall.archboard.jpa.entidade.AssetEntity;
import tech.integrall.archboard.jpa.entidade.TenantKey;

/** {@link AssetStore} padrão ({@code assets.store = database}), na tabela {@code asset}. */
public final class JpaAssetStore implements AssetStore {

    private final ArchBoardPersistence persistence;

    public JpaAssetStore(ArchBoardPersistence persistence) {
        this.persistence = persistence;
    }

    @Override
    public void save(String tenantId, StoredAsset a, byte[] content) {
        persistence.runInTransaction(em -> {
            AssetEntity e = new AssetEntity();
            e.tenantId = tenantId;
            e.id = a.id();
            e.name = a.name();
            e.mediaType = a.mediaType();
            e.size = a.size();
            e.sha256 = a.sha256();
            e.content = content.clone();
            e.createdAt = a.createdAt();
            e.createdBy = a.createdBy();
            em.persist(e);
        });
    }

    @Override
    public Optional<StoredAsset> find(String tenantId, String id) {
        return persistence.inTransaction(em -> em.createQuery(
                        "select new tech.integrall.archboard.core.arquivos.StoredAsset(a.id, a.name, a.mediaType, a.size, a.sha256,"
                                + " a.createdAt, a.createdBy) from AssetEntity a where a.tenantId = :t and a.id = :i", StoredAsset.class)
                .setParameter("t", tenantId).setParameter("i", id).getResultStream().findFirst());
    }

    @Override
    public Optional<byte[]> content(String tenantId, String id) {
        return persistence.inTransaction(em -> em.createQuery(
                        "select a.content from AssetEntity a where a.tenantId = :t and a.id = :i", byte[].class)
                .setParameter("t", tenantId).setParameter("i", id).getResultStream().findFirst());
    }

    @Override
    public List<StoredAsset> list(String tenantId) {
        return persistence.inTransaction(em -> em.createQuery(
                        "select new tech.integrall.archboard.core.arquivos.StoredAsset(a.id, a.name, a.mediaType, a.size, a.sha256,"
                                + " a.createdAt, a.createdBy) from AssetEntity a where a.tenantId = :t order by a.createdAt desc, a.id",
                        StoredAsset.class)
                .setParameter("t", tenantId).getResultList());
    }

    @Override
    public boolean delete(String tenantId, String id) {
        return persistence.inTransaction(em -> {
            AssetEntity e = em.find(AssetEntity.class, new TenantKey(tenantId, id));
            if (e == null) {
                return false;
            }
            em.remove(e);
            return true;
        });
    }
}
