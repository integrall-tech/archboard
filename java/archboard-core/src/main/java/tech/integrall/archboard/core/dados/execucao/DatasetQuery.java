package tech.integrall.archboard.core.dados.execucao;

import java.time.Duration;
import java.util.Map;

/**
 * Uma execução de dataset, já validada pelo núcleo (RFC-001, seção 3).
 *
 * @param datasetKey  dataset
 * @param params      parâmetros declarados, já tipados; ausente opcional não aparece
 * @param maxRows     limite efetivo de linhas
 * @param timeout     limite efetivo de tempo
 * @param dashboardId painel de origem, para auditoria
 * @param widgetId    widget de origem, para auditoria
 */
public record DatasetQuery(String datasetKey, Map<String, Object> params, int maxRows, Duration timeout,
                           String dashboardId, String widgetId) {

    public DatasetQuery {
        params = Map.copyOf(params);
    }
}
