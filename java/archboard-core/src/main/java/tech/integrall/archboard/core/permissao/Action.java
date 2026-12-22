package tech.integrall.archboard.core.permissao;

/** Ações que o {@link PermissionEvaluator} decide (RFC-001, seção 4). */
public enum Action {
    /** Ler: rascunho e versões para autores; publicação para quem a recebe. */
    VIEW,
    /** Criar, alterar, duplicar e excluir rascunho; restaurar versão. */
    EDIT,
    /** Consultar um dataset pela chamada de dados, a partir de um painel que se pode ver. */
    QUERY,
    /** Publicar, reverter, definir destino. */
    PUBLISH,
    /** Criar, alterar, pausar e excluir agendas de envio de um painel, e ver o histórico (ADR-031). */
    SCHEDULE,
    /** Criar e alterar datasets e conexões. */
    MANAGE_DATASETS,
    /** Alterar parâmetros do tenant. */
    MANAGE_SETTINGS,
    /** Gravar recursos da plataforma, fora de qualquer tenant. */
    MANAGE_PLATFORM
}
