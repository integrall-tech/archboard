package tech.integrall.archboard.core.dados;

import tools.jackson.databind.JsonNode;

/**
 * Corpo de {@code POST /data} (RFC-002, seção 4). Só chave de dataset e parâmetros: nunca SQL, URL ou
 * credencial (ADR-007).
 *
 * @param releaseId   publicação em exibição; ou
 * @param dashboardId painel em edição (exatamente um dos dois)
 * @param widgetId    widget que pede os dados
 * @param dataset     chave do dataset
 * @param params      parâmetros declarados pelo dataset
 */
public record DataRequest(String releaseId, String dashboardId, String widgetId, String dataset, JsonNode params) {
}
