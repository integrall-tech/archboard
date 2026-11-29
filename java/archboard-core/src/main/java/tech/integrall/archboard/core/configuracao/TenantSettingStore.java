package tech.integrall.archboard.core.configuracao;

import java.time.Instant;
import java.util.Map;

/**
 * Armazenamento bruto dos parâmetros de tenant, usado pelo {@link DefaultSettingsProvider}. A
 * implementação padrão é a tabela {@code tenant_setting}. Guarda o valor em JSON, sem interpretar.
 */
public interface TenantSettingStore {

    /** Valores gravados pelo tenant: chave para JSON. */
    Map<String, String> load(String tenantId);

    void save(String tenantId, String key, String valueJson, String actor, Instant at);
}
