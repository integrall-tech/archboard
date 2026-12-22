package tech.integrall.archboard.core.auditoria;

/** Tipos de evento de auditoria emitidos pelo núcleo. */
public final class AuditEventTypes {

    public static final String DASHBOARD_CREATED = "dashboard.created";
    public static final String DASHBOARD_DRAFT_SAVED = "dashboard.draft.saved";
    public static final String DASHBOARD_DELETED = "dashboard.deleted";
    public static final String DASHBOARD_VERSION_CREATED = "dashboard.version.created";
    public static final String DASHBOARD_VERSION_RESTORED = "dashboard.version.restored";
    public static final String RELEASE_PUBLISHED = "dashboard.release.published";
    public static final String RELEASE_REVERTED = "dashboard.release.reverted";
    public static final String SETTING_CHANGED = "setting.changed";
    /** Link de exibição de telão criado (ADR-024); o token não entra no evento. */
    public static final String DISPLAY_LINK_CREATED = "display.link.created";
    public static final String DISPLAY_LINK_REVOKED = "display.link.revoked";
    /** Primeiro uso do dia de um link de exibição. */
    public static final String DISPLAY_LINK_USED = "display.link.used";
    /** Rascunho do assistente validado pelo núcleo, com resumo do patch e versão do prompt (ADR-009, adendo). */
    public static final String ASSISTANT_DRAFT_PROPOSED = "assistant.draft.proposed";
    /** Decisão do autor sobre um rascunho do assistente: aceito ou descartado. */
    public static final String ASSISTANT_DRAFT_DECIDED = "assistant.draft.decided";
    /** Arquivo gravado no repositório do tenant (imagem ou fonte), com tipo, tamanho e resumo. */
    public static final String ASSET_UPLOADED = "asset.uploaded";
    public static final String ASSET_DELETED = "asset.deleted";
    /** Painel salvo como template do tenant. */
    public static final String TEMPLATE_SAVED = "template.saved";
    /** Painel criado a partir de um template, com os datasets ausentes. */
    public static final String TEMPLATE_APPLIED = "template.applied";
    public static final String TEMPLATE_DELETED = "template.deleted";
    /** Pacote exportado, com os painéis, os datasets e o número de arquivos. */
    public static final String PACKAGE_EXPORTED = "package.exported";
    /** Pacote importado, com o que foi criado, substituído, copiado e ignorado. */
    public static final String PACKAGE_IMPORTED = "package.imported";
    /** Agenda de envio criada, alterada, pausada, retomada ou excluída (ADR-031, item 10). */
    public static final String SCHEDULE_CREATED = "schedule.created";
    public static final String SCHEDULE_UPDATED = "schedule.updated";
    public static final String SCHEDULE_PAUSED = "schedule.paused";
    public static final String SCHEDULE_RESUMED = "schedule.resumed";
    public static final String SCHEDULE_DELETED = "schedule.deleted";
    /** Uma tentativa de envio de um desenho, sem conteúdo nem destinatários. */
    public static final String SCHEDULE_DELIVERY = "schedule.delivery";

    private AuditEventTypes() {
    }
}
