package tech.integrall.archboard.core.arquivos;

import tech.integrall.archboard.core.contrato.AssetStoreContract;

class InMemoryAssetStoreContractTest extends AssetStoreContract {

    @Override
    protected AssetStore emptyStore() {
        return new InMemoryAssetStore();
    }
}
