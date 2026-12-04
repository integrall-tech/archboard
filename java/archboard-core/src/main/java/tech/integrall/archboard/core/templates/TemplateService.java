package tech.integrall.archboard.core.templates;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import tech.integrall.archboard.core.arquivos.AssetTypes;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditEventTypes;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.catalogo.DatasetService;
import tech.integrall.archboard.core.erro.NotFoundException;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;
import tech.integrall.archboard.core.painel.modelo.Dashboard;
import tech.integrall.archboard.core.permissao.Action;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.ResourceRef;
import tech.integrall.archboard.core.permissao.ResourceType;
import tech.integrall.archboard.core.permissao.Roles;

/**
 * Templates (RFC-004, seção 4; add-templates-packages-server, B.1 a B.4). Quem edita painéis lista, aplica e salva
 * painel como template do tenant; só {@code DASH_ADMIN} apaga, e template do produto não se apaga. Aplicar cria um
 * painel novo e devolve os datasets presentes e ausentes no tenant; widget com dataset ausente fica sem dados.
 */
public final class TemplateService {

    private static final String RESOURCE = "template";
    public static final int MAX_NAME = 100;

    private final TemplateStore store;
    private final TemplateProvider product;
    private final DashboardService dashboards;
    private final DatasetService datasets;
    private final DashboardFormat format;
    private final PermissionEvaluator permissions;
    private final TenantSettings settings;
    private final AuditSink audit;
    private final Clock clock;

    public TemplateService(TemplateStore store, TemplateProvider product, DashboardService dashboards, DatasetService datasets,
                           DashboardFormat format, PermissionEvaluator permissions, TenantSettings settings, AuditSink audit,
                           Clock clock) {
        this.store = Objects.requireNonNull(store, "store");
        this.product = Objects.requireNonNull(product, "product");
        this.dashboards = Objects.requireNonNull(dashboards, "dashboards");
        this.datasets = Objects.requireNonNull(datasets, "datasets");
        this.format = Objects.requireNonNull(format, "format");
        this.permissions = Objects.requireNonNull(permissions, "permissions");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Galeria: os do produto (com {@code templates.product-enabled}) e os do tenant. */
    public List<TemplateSummary> list(Scope scope) {
        requireEdit(scope);
        List<TemplateSummary> out = new ArrayList<>();
        for (DashboardTemplate t : visible(scope)) {
            Dashboard d = format.read(t.documentJson());
            List<String> keys = DashboardService.datasetsOf(d);
            boolean thumb = DashboardTemplate.PRODUCT.equals(t.source())
                    ? product.thumbnail(t.id()).isPresent() : store.thumbnail(scope.tenantId(), t.id()).isPresent();
            out.add(new TemplateSummary(t.id(), t.source(), t.name(), t.category(), d.getLayout().getMode().value(),
                    d.getWidgets() == null ? 0 : d.getWidgets().size(), keys, missing(scope, keys), thumb));
        }
        return out;
    }

    /** O documento do template, migrado para a versão atual. */
    public DashboardTemplate get(Scope scope, String id) {
        requireEdit(scope);
        DashboardTemplate t = find(scope, id);
        return new DashboardTemplate(t.id(), t.source(), t.name(), t.category(), format.write(format.read(t.documentJson())),
                t.createdAt(), t.createdBy());
    }

    public Optional<byte[]> thumbnail(Scope scope, String id) {
        requireEdit(scope);
        DashboardTemplate t = find(scope, id);
        return DashboardTemplate.PRODUCT.equals(t.source()) ? product.thumbnail(t.id()) : store.thumbnail(scope.tenantId(), t.id());
    }

    /**
     * Cria um painel a partir do template.
     *
     * @param name nome do painel novo; sem ele, o do template
     */
    public AppliedTemplate apply(Scope scope, String id, String name) {
        requireEdit(scope);
        DashboardTemplate t = find(scope, id);
        Dashboard d = format.read(t.documentJson());
        d.setId(null);
        if (name != null && !name.isBlank()) {
            d.setName(checkName(name));
        }
        DashboardDraft criado = dashboards.create(scope, format.write(d));
        List<String> keys = DashboardService.datasetsOf(d);
        List<String> ausentes = missing(scope, keys);
        List<String> presentes = keys.stream().filter(k -> !ausentes.contains(k)).toList();
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("dashboardId", criado.id());
        details.put("missingDatasets", ausentes);
        record(scope, AuditEventTypes.TEMPLATE_APPLIED, t.id(), details);
        return new AppliedTemplate(criado, presentes, ausentes);
    }

    /**
     * Salva o rascunho gravado de um painel como template do tenant.
     *
     * @param thumbnail PNG, JPEG ou WebP gerado no navegador, ou {@code null}
     */
    public DashboardTemplate saveFromDashboard(Scope scope, String dashboardId, String name, String category, byte[] thumbnail) {
        requireEdit(scope);
        String nome = checkName(name);
        if (thumbnail != null) {
            long max = settings.get(scope.tenantId(), SettingsCatalog.ASSETS_MAX_SIZE).bytes();
            if (thumbnail.length > max || AssetTypes.detect(thumbnail).filter(AssetTypes.IMAGES::contains).isEmpty()) {
                throw new TemplateException(TemplateException.THUMBNAIL_INVALID, Map.of("limit", max));
            }
        }
        Dashboard d = dashboards.document(scope, dashboardId);
        d.setId(null);
        String categoria = category == null || category.isBlank() ? null : category.strip();
        DashboardTemplate t = new DashboardTemplate(UUID.randomUUID().toString(), DashboardTemplate.TENANT, nome,
                categoria == null ? null : categoria.substring(0, Math.min(categoria.length(), MAX_NAME)),
                format.write(d), clock.instant(), scope.userId());
        store.save(scope.tenantId(), t, thumbnail == null ? null : thumbnail.clone());
        record(scope, AuditEventTypes.TEMPLATE_SAVED, t.id(), Map.of("dashboardId", dashboardId, "name", nome));
        return t;
    }

    public void delete(Scope scope, String id) {
        if (id.startsWith("product:")) {
            throw new TemplateException(TemplateException.READ_ONLY, Map.of("id", id));
        }
        if (!scope.hasRole(Roles.DASH_ADMIN)) {
            throw new PermissionDeniedException("DELETE", RESOURCE);
        }
        if (!store.delete(scope.tenantId(), id)) {
            throw new NotFoundException(RESOURCE, id);
        }
        record(scope, AuditEventTypes.TEMPLATE_DELETED, id, Map.of());
    }

    // ---------------------------------------------------------------------------------------------

    private List<DashboardTemplate> visible(Scope scope) {
        List<DashboardTemplate> all = new ArrayList<>();
        if (settings.get(scope.tenantId(), SettingsCatalog.TEMPLATES_PRODUCT_ENABLED)) {
            all.addAll(product.templates());
        }
        all.addAll(store.list(scope.tenantId()));
        return all;
    }

    private DashboardTemplate find(Scope scope, String id) {
        if (id.startsWith("product:")) {
            return visible(scope).stream().filter(t -> t.id().equals(id)).findFirst()
                    .orElseThrow(() -> new NotFoundException(RESOURCE, id));
        }
        return store.find(scope.tenantId(), id).orElseThrow(() -> new NotFoundException(RESOURCE, id));
    }

    /** Chaves que não existem no tenant (nem como dataset do tenant, nem da plataforma). */
    private List<String> missing(Scope scope, List<String> keys) {
        return keys.stream().filter(k -> datasets.resolve(scope.tenantId(), k).isEmpty()).toList();
    }

    private static String checkName(String name) {
        if (name == null || name.isBlank() || name.strip().length() > MAX_NAME) {
            throw new TemplateException(TemplateException.NAME_INVALID, Map.of("max", MAX_NAME));
        }
        return name.strip();
    }

    private void requireEdit(Scope scope) {
        if (!permissions.can(scope, Action.EDIT, ResourceRef.collection(ResourceType.DASHBOARD))) {
            throw new PermissionDeniedException(Action.EDIT.name(), ResourceType.DASHBOARD.name());
        }
    }

    private void record(Scope scope, String type, String id, Map<String, Object> details) {
        audit.record(new AuditEvent(type, scope.tenantId(), scope.userId(), clock.instant(), RESOURCE, id, details));
    }
}
