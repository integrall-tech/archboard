package tech.integrall.archboard.core.painel.armazenamento;

import tech.integrall.archboard.core.contrato.DashboardStoreContract;

class InMemoryDashboardStoreContractTest extends DashboardStoreContract {

    @Override
    protected DashboardStore emptyStore() {
        return new InMemoryDashboardStore();
    }
}
