package tech.integrall.archboard.core.assistente;

import tools.jackson.databind.JsonNode;

/**
 * As ferramentas do agente (ADR-009), presas a uma mensagem: sessão, usuário, painel e orçamento. Toda ferramenta
 * devolve JSON, que a implementação repassa ao modelo como resultado da chamada.
 *
 * <p>Não há ferramenta para aplicar o patch, publicar, criar dataset ou ler linhas de dados (RFC-004, seção 2.4).
 * Cada chamada conta para {@code assistant.max-tool-calls}; passar do limite lança
 * {@link AssistantBudgetExceededException}.
 */
public interface AssistantTools {

    String LIST_WIDGET_TYPES = "listWidgetTypes";
    String LIST_DATASETS = "listDatasets";
    String GET_DASHBOARD_CONTEXT = "getDashboardContext";
    String PROPOSE_PATCH = "proposePatch";
    String RENDER_DRAFT = "renderDraft";
    String ASK_USER = "askUser";

    /** Catálogo de tipos de widget da sessão, com contrato de dados e {@code aiDescription}. */
    JsonNode listWidgetTypes();

    /**
     * Datasets visíveis ao usuário, com parâmetros e campos de saída. Amostras de linhas só com
     * {@code assistant.send-data-samples} ligado.
     */
    JsonNode listDatasets();

    /** O painel (sem linhas de dados), a seleção atual, o modo de layout e o rascunho em discussão, se houver. */
    JsonNode getDashboardContext();

    /**
     * Valida um patch. Válido: devolve {@code {ok: true, draftId, summary}}. Inválido: devolve
     * {@code {ok: false, violations: [{path, code, params}]}}, para o agente corrigir ou perguntar.
     */
    JsonNode proposePatch(JsonNode patch);

    /** Mostra no designer um patch já aceito por {@link #proposePatch}. */
    JsonNode renderDraft(String draftId);

    /** Pergunta ao autor; a resposta chega na próxima mensagem. */
    JsonNode askUser(String question);

    /**
     * Informa os tokens usados até aqui na mensagem (entrada e saída, somados). Passar de
     * {@code assistant.max-tokens-per-message} lança {@link AssistantBudgetExceededException}.
     */
    void reportTokens(int totalTokens);

    /**
     * Chama uma ferramenta pelo nome, com os argumentos que o modelo mandou. Nome desconhecido ou argumento
     * faltando voltam como {@code {ok: false, error}}, para o modelo corrigir.
     */
    JsonNode call(String name, JsonNode arguments);
}
