package tech.integrall.archboard.core.painel;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.UUID;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditEventTypes;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.erro.NotFoundException;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;
import tech.integrall.archboard.core.painel.armazenamento.DashboardRelease;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;
import tech.integrall.archboard.core.painel.armazenamento.DashboardVersion;
import tech.integrall.archboard.core.painel.armazenamento.ReleaseTarget;
import tech.integrall.archboard.core.painel.modelo.Dashboard;
import tech.integrall.archboard.core.painel.modelo.Widget;
import tech.integrall.archboard.core.permissao.Action;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.ResourceRef;
import tech.integrall.archboard.core.permissao.ResourceType;

/**
 * Regras de painel, versão e publicação. O starter e a camada REST só chamam este serviço.
 *
 * <p>Em toda operação: o tenant vem do {@link Scope}; a permissão é decidida antes de tocar no
 * armazenamento; o documento é validado e gravado na versão atual do formato; a alteração gera evento
 * de auditoria. Painel de outro tenant responde como inexistente.
 */
public final class DashboardService {

    private static final String RESOURCE_DASHBOARD = "dashboard";
    private static final String RESOURCE_VERSION = "dashboard-version";
    private static final String RESOURCE_RELEASE = "release";

    private final DashboardStore store;
    private final PermissionEvaluator permissions;
    private final AuditSink audit;
    private final DashboardFormat format;
    private final TenantSettings settings;
    private final Clock clock;
    private final List<PublicationRule> publicationRules;

    /** Código da publicação recusada por regra; o parâmetro {@code dataset} nomeia o primeiro dataset barrado. */
    public static final String PUBLICATION_REJECTED = "dashboard.publication.rejected";

    public DashboardService(DashboardStore store, PermissionEvaluator permissions, AuditSink audit,
                            DashboardFormat format, TenantSettings settings, Clock clock) {
        this(store, permissions, audit, format, settings, clock, List.of());
    }

    public DashboardService(DashboardStore store, PermissionEvaluator permissions, AuditSink audit,
                            DashboardFormat format, TenantSettings settings, Clock clock,
                            List<PublicationRule> publicationRules) {
        this.publicationRules = List.copyOf(publicationRules);
        this.store = Objects.requireNonNull(store, "store");
        this.permissions = Objects.requireNonNull(permissions, "permissions");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.format = Objects.requireNonNull(format, "format");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    // ---------------------------------------------------------------------------------------------
    // Rascunho

    /** Cria um painel. O identificador é atribuído aqui; o do documento recebido é ignorado. */
    public DashboardDraft create(Scope scope, String documentJson) {
        require(scope, Action.EDIT, ResourceRef.collection(ResourceType.DASHBOARD));
        Dashboard dashboard = format.read(documentJson);
        tenantRules(scope, dashboard, false);
        String id = UUID.randomUUID().toString();
        dashboard.setId(id);
        var now = now();
        DashboardDraft saved = store.insert(scope.tenantId(), new DashboardDraft(
                id, dashboard.getName(), format.write(dashboard), now, scope.userId(), now, scope.userId(), null));
        record(scope, AuditEventTypes.DASHBOARD_CREATED, RESOURCE_DASHBOARD, id, Map.of());
        return saved;
    }

    /** Grava o rascunho. O identificador do documento passa a ser o do painel. */
    public DashboardDraft saveDraft(Scope scope, String dashboardId, String documentJson) {
        return saveDraft(scope, dashboardId, documentJson, null);
    }

    /**
     * Grava o rascunho só se a revisão lida pelo cliente ainda for a atual (ADR-023). Sem revisão
     * ({@code null}), grava como antes.
     *
     * @throws DashboardConflictException o rascunho mudou desde a leitura
     */
    public DashboardDraft saveDraft(Scope scope, String dashboardId, String documentJson, String expectedRevision) {
        require(scope, Action.EDIT, ResourceRef.of(ResourceType.DASHBOARD, dashboardId));
        DashboardDraft current = draftOrNotFound(scope, dashboardId);
        if (expectedRevision != null && !expectedRevision.equals(current.revision())) {
            throw new DashboardConflictException(dashboardId);
        }
        Dashboard dashboard = format.read(documentJson);
        tenantRules(scope, dashboard, false);
        dashboard.setId(dashboardId);
        DashboardDraft next = current.withContent(dashboard.getName(), format.write(dashboard), now(), scope.userId());
        DashboardDraft saved;
        if (expectedRevision == null) {
            saved = store.update(scope.tenantId(), next)
                    .orElseThrow(() -> new NotFoundException(RESOURCE_DASHBOARD, dashboardId));
        } else {
            // A conferência e a gravação são atômicas no armazenamento: outra gravação no meio vira conflito.
            saved = store.updateIfUnchanged(scope.tenantId(), next, current.updatedAt()).orElseThrow(() ->
                    store.find(scope.tenantId(), dashboardId).isPresent()
                            ? new DashboardConflictException(dashboardId)
                            : new NotFoundException(RESOURCE_DASHBOARD, dashboardId));
        }
        record(scope, AuditEventTypes.DASHBOARD_DRAFT_SAVED, RESOURCE_DASHBOARD, dashboardId, Map.of());
        return saved;
    }

    public DashboardDraft get(Scope scope, String dashboardId) {
        require(scope, Action.VIEW, ResourceRef.of(ResourceType.DASHBOARD, dashboardId));
        return draftOrNotFound(scope, dashboardId);
    }

    /** O documento do rascunho, migrado para a versão atual do formato. */
    public Dashboard document(Scope scope, String dashboardId) {
        return format.read(get(scope, dashboardId).documentJson());
    }

    public List<DashboardDraft> list(Scope scope) {
        require(scope, Action.VIEW, ResourceRef.collection(ResourceType.DASHBOARD));
        return store.list(scope.tenantId());
    }

    /** Lista de painéis com o modo de layout e os destinos da publicação ativa (ADR-023). */
    public List<DashboardListing> listing(Scope scope) {
        return list(scope).stream().map(d -> {
            java.util.Optional<DashboardRelease> active = d.activeReleaseId() == null ? java.util.Optional.empty()
                    : store.release(scope.tenantId(), d.activeReleaseId());
            return new DashboardListing(d, layoutMode(d), active.map(DashboardRelease::number).orElse(null),
                    active.map(DashboardRelease::targets).orElse(List.of()));
        }).toList();
    }

    private String layoutMode(DashboardDraft d) {
        var layout = format.read(d.documentJson()).getLayout();
        return layout == null || layout.getMode() == null ? null : layout.getMode().value();
    }

    /** Instante de gravação na precisão do armazenamento (microssegundos), para a revisão bater depois da leitura. */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    public void delete(Scope scope, String dashboardId) {
        require(scope, Action.EDIT, ResourceRef.of(ResourceType.DASHBOARD, dashboardId));
        if (!store.delete(scope.tenantId(), dashboardId)) {
            throw new NotFoundException(RESOURCE_DASHBOARD, dashboardId);
        }
        record(scope, AuditEventTypes.DASHBOARD_DELETED, RESOURCE_DASHBOARD, dashboardId, Map.of());
    }

    /**
     * Copia o rascunho para um painel novo. O nome da cópia vem de quem chama: o núcleo não fixa texto
     * de interface.
     */
    public DashboardDraft duplicate(Scope scope, String dashboardId, String newName) {
        Dashboard copy = document(scope, dashboardId);
        copy.setName(newName);
        return create(scope, format.write(copy));
    }

    // ---------------------------------------------------------------------------------------------
    // Versões

    /** Guarda o rascunho atual como nova versão do histórico. */
    public DashboardVersion createVersion(Scope scope, String dashboardId, String label) {
        require(scope, Action.EDIT, ResourceRef.of(ResourceType.DASHBOARD, dashboardId));
        DashboardDraft draft = draftOrNotFound(scope, dashboardId);
        DashboardVersion saved = store.addVersion(scope.tenantId(), new DashboardVersion(
                null, dashboardId, 0, draft.documentJson(), label, clock.instant(), scope.userId()));
        record(scope, AuditEventTypes.DASHBOARD_VERSION_CREATED, RESOURCE_DASHBOARD, dashboardId,
                Map.of("version", saved.number()));
        return saved;
    }

    public List<DashboardVersion> versions(Scope scope, String dashboardId) {
        get(scope, dashboardId);
        return store.versions(scope.tenantId(), dashboardId);
    }

    public DashboardVersion version(Scope scope, String dashboardId, int number) {
        get(scope, dashboardId);
        return store.version(scope.tenantId(), dashboardId, number)
                .orElseThrow(() -> new NotFoundException(RESOURCE_VERSION, dashboardId + "/" + number));
    }

    /** O rascunho passa a ter o documento da versão; o histórico não muda. */
    public DashboardDraft restoreVersion(Scope scope, String dashboardId, int number) {
        require(scope, Action.EDIT, ResourceRef.of(ResourceType.DASHBOARD, dashboardId));
        DashboardVersion version = version(scope, dashboardId, number);
        DashboardDraft saved = saveDraft(scope, dashboardId, version.documentJson());
        record(scope, AuditEventTypes.DASHBOARD_VERSION_RESTORED, RESOURCE_DASHBOARD, dashboardId,
                Map.of("version", number));
        return saved;
    }

    // ---------------------------------------------------------------------------------------------
    // Publicações

    /**
     * Publica o rascunho atual: copia o documento e a lista de datasets usados, e a publicação nova
     * passa a ser a ativa (RFC-004, seção 3). Edições posteriores do rascunho não a alteram.
     */
    public DashboardRelease publish(Scope scope, String dashboardId, List<ReleaseTarget> targets) {
        require(scope, Action.PUBLISH, ResourceRef.of(ResourceType.DASHBOARD, dashboardId));
        DashboardDraft draft = draftOrNotFound(scope, dashboardId);
        Dashboard dashboard = format.read(draft.documentJson());
        // Limite reduzido depois da gravação: a publicação aponta o painel que excede (RFC-005, regra 3).
        tenantRules(scope, dashboard, true);
        List<String> datasets = datasetsOf(dashboard);
        List<Violation> rejected = new java.util.ArrayList<>();
        publicationRules.forEach(rule -> rejected.addAll(rule.check(scope, dashboard, datasets)));
        if (!rejected.isEmpty()) {
            Object dataset = rejected.get(0).params().getOrDefault("dataset", "");
            throw new tech.integrall.archboard.core.erro.InvalidDocumentException(PUBLICATION_REJECTED,
                    Map.of("dataset", dataset), rejected);
        }
        DashboardRelease saved = store.addRelease(scope.tenantId(), new DashboardRelease(
                null, dashboardId, 0, format.write(dashboard), datasets, targets,
                clock.instant(), scope.userId()));
        record(scope, AuditEventTypes.RELEASE_PUBLISHED, RESOURCE_RELEASE, saved.id(),
                Map.of("dashboardId", dashboardId, "number", saved.number()));
        return saved;
    }

    public List<DashboardRelease> releases(Scope scope, String dashboardId) {
        get(scope, dashboardId);
        return store.releases(scope.tenantId(), dashboardId);
    }

    /**
     * Lê uma publicação para exibição. Quem pode ver o painel (autores, publicadores, administradores)
     * lê qualquer publicação do tenant; os demais só as ativas cujo destino os alcança.
     */
    public DashboardRelease release(Scope scope, String releaseId) {
        require(scope, Action.VIEW, ResourceRef.of(ResourceType.RELEASE, releaseId));
        DashboardRelease release = store.release(scope.tenantId(), releaseId)
                .orElseThrow(() -> new NotFoundException(RESOURCE_RELEASE, releaseId));
        if (permissions.can(scope, Action.VIEW, ResourceRef.of(ResourceType.DASHBOARD, release.dashboardId()))) {
            return release;
        }
        boolean reachable = store.activeReleasesFor(scope.tenantId(), null, scope.userId(), scope.roles()).stream()
                .anyMatch(r -> r.id().equals(releaseId));
        if (!reachable) {
            throw new NotFoundException(RESOURCE_RELEASE, releaseId);
        }
        return release;
    }

    /** Reativa uma publicação anterior do painel e registra quem fez. */
    public DashboardDraft revert(Scope scope, String dashboardId, String releaseId) {
        require(scope, Action.PUBLISH, ResourceRef.of(ResourceType.DASHBOARD, dashboardId));
        draftOrNotFound(scope, dashboardId);
        if (!store.activateRelease(scope.tenantId(), dashboardId, releaseId)) {
            throw new NotFoundException(RESOURCE_RELEASE, releaseId);
        }
        record(scope, AuditEventTypes.RELEASE_REVERTED, RESOURCE_RELEASE, releaseId, Map.of("dashboardId", dashboardId));
        return draftOrNotFound(scope, dashboardId);
    }

    /** A publicação mais recente no slot para o usuário do escopo, se houver. */
    public java.util.Optional<DashboardRelease> releaseInSlot(Scope scope, String slot) {
        require(scope, Action.VIEW, ResourceRef.collection(ResourceType.RELEASE));
        return store.activeReleasesFor(scope.tenantId(), slot, scope.userId(), scope.roles()).stream().findFirst();
    }

    // ---------------------------------------------------------------------------------------------

    /**
     * Regras de nível de painel que dependem do tenant (RFC-005, seção 4): o intervalo de atualização
     * respeita {@code data.min-refresh} e o modo de layout respeita {@code layout.modes-enabled}.
     */
    /** As regras do tenant que valem ao salvar o rascunho, para quem grava painéis por outro caminho (pacotes, ADR-028). */
    public void checkTenantRules(Scope scope, Dashboard dashboard) {
        tenantRules(scope, dashboard, false);
    }

    private void tenantRules(Scope scope, Dashboard dashboard, boolean publicacao) {
        List<Violation> violations = new java.util.ArrayList<>();
        // Blueprint (RFC-004, seção 1.3): nós, portas, expressões, ciclos e destinos; na publicação, também órfãos.
        violations.addAll(tech.integrall.archboard.core.blueprint.BlueprintValidator.validar(dashboard,
                new tech.integrall.archboard.core.blueprint.BlueprintValidator.Contexto(
                        new tech.integrall.archboard.core.blueprint.LimitesDeExpressao(
                                settings.get(scope.tenantId(), SettingsCatalog.BLUEPRINT_MAX_EXPRESSION_DEPTH),
                                settings.get(scope.tenantId(), SettingsCatalog.BLUEPRINT_MAX_EXPRESSION_OPS),
                                settings.get(scope.tenantId(), SettingsCatalog.BLUEPRINT_MAX_LIST_SIZE)),
                        settings.get(scope.tenantId(), SettingsCatalog.DATA_MIN_REFRESH).toSeconds(),
                        settings.get(scope.tenantId(), SettingsCatalog.BLUEPRINT_NAVIGATE_ROUTES),
                        settings.get(scope.tenantId(), SettingsCatalog.PUBLISH_SLOTS)),
                publicacao));
        // iframe só com origem permitida (RFC-003, seção 4), ao salvar e ao publicar.
        violations.addAll(IframeOrigins.check(dashboard, settings.get(scope.tenantId(), SettingsCatalog.WIDGETS_IFRAME_ALLOWED_ORIGINS)));
        java.time.Duration minRefresh = settings.get(scope.tenantId(), SettingsCatalog.DATA_MIN_REFRESH);
        Integer interval = dashboard.getRefresh() == null ? null : dashboard.getRefresh().getIntervalSeconds();
        if (interval != null && interval < minRefresh.toSeconds()) {
            violations.add(new Violation("$.refresh.intervalSeconds", ViolationCodes.MINIMUM,
                    Map.of("limit", minRefresh.toSeconds(), "setting", SettingsCatalog.DATA_MIN_REFRESH.key())));
        }
        List<String> modes = settings.get(scope.tenantId(), SettingsCatalog.LAYOUT_MODES_ENABLED);
        String mode = dashboard.getLayout().getMode().value();
        if (!modes.contains(mode)) {
            violations.add(new Violation("$.layout.mode", ViolationCodes.ENUM,
                    Map.of("allowed", modes, "setting", SettingsCatalog.LAYOUT_MODES_ENABLED.key())));
        }
        if (!violations.isEmpty()) {
            throw new DashboardValidationException(violations);
        }
    }

    /** Chaves dos datasets usados pelos widgets, sem repetição e em ordem. */
    public static List<String> datasetsOf(Dashboard dashboard) {
        TreeSet<String> keys = new TreeSet<>();
        if (dashboard.getWidgets() != null) {
            for (Widget widget : dashboard.getWidgets()) {
                if (widget.getData() != null && widget.getData().getDataset() != null) {
                    keys.add(widget.getData().getDataset());
                }
            }
        }
        return List.copyOf(keys);
    }

    private DashboardDraft draftOrNotFound(Scope scope, String dashboardId) {
        return store.find(scope.tenantId(), dashboardId)
                .orElseThrow(() -> new NotFoundException(RESOURCE_DASHBOARD, dashboardId));
    }

    private void require(Scope scope, Action action, ResourceRef resource) {
        if (!permissions.can(scope, action, resource)) {
            throw new PermissionDeniedException(action.name(), resource.type().name());
        }
    }

    private void record(Scope scope, String type, String resourceType, String resourceId, Map<String, Object> details) {
        audit.record(new AuditEvent(type, scope.tenantId(), scope.userId(), clock.instant(),
                resourceType, resourceId, details));
    }
}
