package tech.integrall.archboard.core.assistente;

import tech.integrall.archboard.core.contrato.AssistantSessionStoreContract;

class InMemoryAssistantSessionStoreContractTest extends AssistantSessionStoreContract {

    @Override
    protected AssistantSessionStore emptyStore() {
        return new InMemoryAssistantSessionStore();
    }
}
