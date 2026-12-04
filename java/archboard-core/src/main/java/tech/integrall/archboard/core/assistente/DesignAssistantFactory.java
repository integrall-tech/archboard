package tech.integrall.archboard.core.assistente;

/**
 * Monta a implementação padrão do assistente para uma chave de provedor (ADR-026, adendo). O núcleo não tem
 * cliente de modelo: a fábrica vem do módulo {@code archboard-assistant}. A chave chega já decifrada, só na
 * memória do servidor, a cada mensagem.
 */
@FunctionalInterface
public interface DesignAssistantFactory {

    /**
     * @param baseUrl URL base da API do provedor (da conexão {@code llm} ou de {@code assistant.base-url})
     * @param apiKey  chave do provedor
     */
    DesignAssistant create(String baseUrl, String apiKey);
}
