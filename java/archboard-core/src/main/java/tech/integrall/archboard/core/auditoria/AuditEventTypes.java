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

    private AuditEventTypes() {
    }
}
