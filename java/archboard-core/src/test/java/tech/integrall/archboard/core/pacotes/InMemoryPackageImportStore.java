package tech.integrall.archboard.core.pacotes;

import java.util.HashSet;
import java.util.Set;
import tech.integrall.archboard.core.arquivos.AssetStore;
import tech.integrall.archboard.core.dados.catalogo.DatasetStore;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;

/** {@link PackageImportStore} sobre as lojas em memória, para os testes: confere tudo antes de gravar qualquer coisa. */
public final class InMemoryPackageImportStore implements PackageImportStore {

    private final DashboardStore dashboards;
    private final DatasetStore datasets;
    private final AssetStore assets;

    public InMemoryPackageImportStore(DashboardStore dashboards, DatasetStore datasets, AssetStore assets) {
        this.dashboards = dashboards;
        this.datasets = datasets;
        this.assets = assets;
    }

    @Override
    public synchronized void importAll(String tenantId, PackageImportBatch batch) {
        Set<String> ids = new HashSet<>();
        for (DashboardDraft d : batch.inserts()) {
            if (!ids.add(d.id()) || dashboards.find(tenantId, d.id()).isPresent()) {
                throw new IllegalStateException("painel já existe: " + d.id());
            }
        }
        for (DashboardDraft d : batch.replacements()) {
            if (dashboards.find(tenantId, d.id()).isEmpty()) {
                throw new IllegalStateException("painel não existe: " + d.id());
            }
        }
        for (PackageImportBatch.AssetWrite a : batch.assets()) {
            if (assets.find(tenantId, a.asset().id()).isPresent()) {
                throw new IllegalStateException("arquivo já existe: " + a.asset().id());
            }
        }
        batch.inserts().forEach(d -> dashboards.insert(tenantId, d));
        batch.replacements().forEach(d -> dashboards.update(tenantId, d));
        batch.datasets().forEach(d -> datasets.save(tenantId, d.key(), d.definitionJson(), d.actor(), d.at()));
        batch.assets().forEach(a -> assets.save(tenantId, a.asset(), a.content()));
    }
}
