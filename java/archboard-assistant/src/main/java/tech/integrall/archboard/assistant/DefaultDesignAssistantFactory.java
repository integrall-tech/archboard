package tech.integrall.archboard.assistant;

import tech.integrall.archboard.core.assistente.DesignAssistant;
import tech.integrall.archboard.core.assistente.DesignAssistantFactory;

/**
 * A implementação padrão para uma chave (ADR-026, adendo): o laço de ferramentas sobre a API compatível com a da
 * OpenAI, na URL da conexão {@code llm} do tenant ou em {@code assistant.base-url}.
 */
public final class DefaultDesignAssistantFactory implements DesignAssistantFactory {

    @Override
    public DesignAssistant create(String baseUrl, String apiKey) {
        return new DefaultDesignAssistant(new OpenAiCompatibleProvider(baseUrl, apiKey));
    }
}
