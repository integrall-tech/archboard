package tech.integrall.archboard.jpa;

import tech.integrall.archboard.core.pacotes.PackageImportBatch;
import tech.integrall.archboard.core.pacotes.PackageImportStore;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;
import tech.integrall.archboard.jpa.entidade.AssetEntity;
import tech.integrall.archboard.jpa.entidade.DashboardEntity;
import tech.integrall.archboard.jpa.entidade.DatasetEntity;
import tech.integrall.archboard.jpa.entidade.TenantKey;
import tech.integrall.archboard.jpa.entidade.TenantKeyed;

/**
 * {@link PackageImportStore} padrão (ADR-028): o lote inteiro numa transação do banco. Qualquer falha (id repetido,
 * painel a substituir que sumiu) desfaz tudo.
 */
public final class JpaPackageImportStore implements PackageImportStore {

    private final ArchBoardPersistence persistence;

    public JpaPackageImportStore(ArchBoardPersistence persistence) {
        this.persistence = persistence;
    }

    @Override
    public void importAll(String tenantId, PackageImportBatch batch) {
        persistence.runInTransaction(em -> {
            for (DashboardDraft d : batch.inserts()) {
                if (em.find(DashboardEntity.class, new TenantKey(tenantId, d.id())) != null) {
                    throw new IllegalStateException("painel já existe: " + d.id());
                }
                DashboardEntity e = new DashboardEntity();
                e.tenantId = tenantId;
                e.id = d.id();
                e.name = d.name();
                e.document = d.documentJson();
                e.createdAt = d.createdAt();
                e.createdBy = d.createdBy();
                e.updatedAt = d.updatedAt();
                e.updatedBy = d.updatedBy();
                e.activeReleaseId = null;
                em.persist(e);
            }
            for (DashboardDraft d : batch.replacements()) {
                DashboardEntity e = em.find(DashboardEntity.class, new TenantKey(tenantId, d.id()));
                if (e == null) {
                    throw new IllegalStateException("painel não existe: " + d.id());
                }
                e.name = d.name();
                e.document = d.documentJson();
                e.updatedAt = d.updatedAt();
                e.updatedBy = d.updatedBy();
            }
            for (PackageImportBatch.DatasetWrite w : batch.datasets()) {
                DatasetEntity e = em.find(DatasetEntity.class, new TenantKeyed(tenantId, w.key()));
                boolean novo = e == null;
                if (novo) {
                    e = new DatasetEntity();
                    e.tenantId = tenantId;
                    e.key = w.key();
                }
                e.definition = w.definitionJson();
                e.updatedAt = w.at();
                e.updatedBy = w.actor();
                if (novo) {
                    em.persist(e);
                }
            }
            for (PackageImportBatch.AssetWrite w : batch.assets()) {
                if (em.find(AssetEntity.class, new TenantKey(tenantId, w.asset().id())) != null) {
                    throw new IllegalStateException("arquivo já existe: " + w.asset().id());
                }
                AssetEntity e = new AssetEntity();
                e.tenantId = tenantId;
                e.id = w.asset().id();
                e.name = w.asset().name();
                e.mediaType = w.asset().mediaType();
                e.size = w.asset().size();
                e.sha256 = w.asset().sha256();
                e.content = w.content().clone();
                e.createdAt = w.asset().createdAt();
                e.createdBy = w.asset().createdBy();
                em.persist(e);
            }
            em.flush();
        });
    }
}
