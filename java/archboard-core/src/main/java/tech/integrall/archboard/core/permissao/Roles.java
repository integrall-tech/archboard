package tech.integrall.archboard.core.permissao;

/** Papéis padrão do ArchBoard (RFC-001, seção 4). */
public final class Roles {

    public static final String DASH_VIEWER = "DASH_VIEWER";
    public static final String DASH_AUTHOR = "DASH_AUTHOR";
    public static final String DASH_PUBLISHER = "DASH_PUBLISHER";
    public static final String DATASET_ADMIN = "DATASET_ADMIN";
    public static final String DASH_ADMIN = "DASH_ADMIN";
    public static final String PLATFORM_ADMIN = "PLATFORM_ADMIN";

    /** Os papéis que o ArchBoard reconhece, do mais restrito ao mais amplo (RFC-001, seção 4). */
    public static final java.util.List<String> ALL = java.util.List.of(DASH_VIEWER, DASH_AUTHOR, DASH_PUBLISHER, DATASET_ADMIN,
            DASH_ADMIN, PLATFORM_ADMIN);

    private Roles() {
    }
}
