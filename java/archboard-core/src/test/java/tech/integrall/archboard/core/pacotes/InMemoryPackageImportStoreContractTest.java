package tech.integrall.archboard.core.pacotes;

import tech.integrall.archboard.core.arquivos.InMemoryAssetStore;
import tech.integrall.archboard.core.contrato.PackageImportStoreContract;
import tech.integrall.archboard.core.dados.InMemoryDatasetStore;
import tech.integrall.archboard.core.painel.armazenamento.InMemoryDashboardStore;

class InMemoryPackageImportStoreContractTest extends PackageImportStoreContract {

    @Override
    protected Stores emptyStores() {
        InMemoryDashboardStore d = new InMemoryDashboardStore();
        InMemoryDatasetStore ds = new InMemoryDatasetStore();
        InMemoryAssetStore a = new InMemoryAssetStore();
        return new Stores(new InMemoryPackageImportStore(d, ds, a), d, ds, a);
    }
}
