package tech.integrall.archboard.core.templates;

import tech.integrall.archboard.core.contrato.TemplateStoreContract;

class InMemoryTemplateStoreContractTest extends TemplateStoreContract {

    @Override
    protected TemplateStore emptyStore() {
        return new InMemoryTemplateStore();
    }
}
