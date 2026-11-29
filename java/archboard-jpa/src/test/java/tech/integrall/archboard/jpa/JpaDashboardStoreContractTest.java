package tech.integrall.archboard.jpa;

import tech.integrall.archboard.core.contrato.DashboardStoreContract;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;

/** A suíte de contrato do núcleo contra o PostgreSQL (tarefa 3.3). */
class JpaDashboardStoreContractTest extends DashboardStoreContract {

    @Override
    protected DashboardStore emptyStore() {
        PostgresDeTeste.limpar();
        return new JpaDashboardStore(PostgresDeTeste.persistence());
    }
}
