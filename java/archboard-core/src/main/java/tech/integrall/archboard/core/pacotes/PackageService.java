package tech.integrall.archboard.core.pacotes;

import java.io.InputStream;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import tech.integrall.archboard.core.arquivos.AssetService;
import tech.integrall.archboard.core.arquivos.AssetStore;
import tech.integrall.archboard.core.arquivos.StoredAsset;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditEventTypes;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.catalogo.CatalogEntry;
import tech.integrall.archboard.core.dados.catalogo.DatasetOrigin;
import tech.integrall.archboard.core.dados.catalogo.DatasetService;
import tech.integrall.archboard.core.dados.conexao.ConnectionStore;
import tech.integrall.archboard.core.erro.InvalidDocumentException;
import tech.integrall.archboard.core.erro.NotFoundException;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;
import tech.integrall.archboard.core.painel.modelo.Dashboard;
import tech.integrall.archboard.core.permissao.Roles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Pacotes (RFC-004, seção 5; ADR-012, adendo de 04/12/2026; ADR-028): exportar e analisar. Só {@code DASH_ADMIN},
 * com {@code packages.export-enabled} ou {@code packages.import-enabled}. A análise não grava nada.
 */
public final class PackageService {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String RESOURCE = "package";
    /** Versão do núcleo que exporta (manifesto do jar); {@code dev} fora de um jar publicado. */
    public static final String EDITOR_VERSION = Optional.ofNullable(PackageService.class.getPackage().getImplementationVersion())
            .orElse("dev");

    private final DashboardStore dashboardStore;
    private final DashboardService dashboards;
    private final DatasetService datasets;
    private final ConnectionStore connections;
    private final AssetStore assets;
    private final DashboardFormat format;
    private final TenantSettings settings;
    private final InstallationSettings installation;
    private final AuditSink audit;
    private final Clock clock;

    /** @param connections pode ser {@code null}: sem loja de conexões, o relatório não confere a conexão dos datasets */
    public PackageService(DashboardStore dashboardStore, DashboardService dashboards, DatasetService datasets, ConnectionStore connections,
                          AssetStore assets, DashboardFormat format, TenantSettings settings, InstallationSettings installation,
                          AuditSink audit, Clock clock) {
        this.dashboardStore = Objects.requireNonNull(dashboardStore, "dashboardStore");
        this.dashboards = Objects.requireNonNull(dashboards, "dashboards");
        this.datasets = Objects.requireNonNull(datasets, "datasets");
        this.connections = connections;
        this.assets = Objects.requireNonNull(assets, "assets");
        this.format = Objects.requireNonNull(format, "format");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.installation = Objects.requireNonNull(installation, "installation");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Pacote exportado e o nome sugerido do arquivo. */
    public record ExportedPackage(String fileName, byte[] content) {
    }

    // ---------------------------------------------------------------------------------------------
    // Exportação (C.1)

    /**
     * Exporta os rascunhos dos painéis, as definições de dataset do tenant que eles usam e os arquivos que referenciam.
     * Datasets da plataforma e de provider, conexões, publicações, versões e linhas de dados ficam de fora.
     */
    public ExportedPackage export(Scope scope, List<String> dashboardIds) {
        requireAdmin(scope, SettingsCatalog.PACKAGES_EXPORT_ENABLED);
        if (dashboardIds == null || dashboardIds.isEmpty()) {
            throw new PackageException(PackageException.INVALID, Map.of("entry", "dashboards", "reason", "empty"));
        }
        Map<String, PackageFormat.NamedDashboard> paineis = new LinkedHashMap<>();
        Set<String> chaves = new LinkedHashSet<>();
        Set<String> arquivos = new LinkedHashSet<>();
        for (String id : new LinkedHashSet<>(dashboardIds)) {
            DashboardDraft draft = dashboardStore.find(scope.tenantId(), id).orElseThrow(() -> new NotFoundException("dashboard", id));
            Dashboard d = format.read(draft.documentJson());
            String json = format.write(d);
            paineis.put(id, new PackageFormat.NamedDashboard(json, draft.name(), format.currentVersion()));
            chaves.addAll(DashboardService.datasetsOf(d));
            arquivos.addAll(AssetService.referencedImages(json));
        }
        Map<String, JsonNode> defs = new LinkedHashMap<>();
        for (String k : chaves) {
            datasets.resolve(scope.tenantId(), k).filter(e -> e.origin() == DatasetOrigin.TENANT)
                    .ifPresent(e -> defs.put(k, e.definition().document()));
        }
        List<PackageAsset> recursos = new ArrayList<>();
        for (String id : arquivos) {
            Optional<StoredAsset> a = assets.find(scope.tenantId(), id);
            Optional<byte[]> bytes = assets.content(scope.tenantId(), id);
            if (a.isPresent() && bytes.isPresent()) {
                recursos.add(new PackageAsset(PackageFormat.assetPath(id, a.get().mediaType()), id, a.get().mediaType(), bytes.get()));
            }
        }
        java.time.Instant agora = clock.instant();
        byte[] zip = PackageFormat.write(EDITOR_VERSION, agora.toString(), paineis, defs, recursos);
        record(scope, AuditEventTypes.PACKAGE_EXPORTED, Map.of("dashboards", List.copyOf(paineis.keySet()),
                "datasets", List.copyOf(defs.keySet()), "assets", recursos.size()));
        String data = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC).format(agora);
        return new ExportedPackage("archboard-paineis-" + data + ".zip", zip);
    }

    // ---------------------------------------------------------------------------------------------
    // Análise (C.3)

    /** Lê e confere o pacote e devolve o relatório, sem gravar nada. */
    public PackageReport analyze(Scope scope, InputStream in) {
        requireAdmin(scope, SettingsCatalog.PACKAGES_IMPORT_ENABLED);
        return analyze(scope, read(in)).report();
    }

    /** Pacote lido, painéis validados e o relatório; base também da importação (ADR-028). */
    record Analysis(PackageContents contents, Map<String, Dashboard> dashboards, PackageReport report) {
    }

    PackageContents read(InputStream in) {
        return PackageFormat.read(in, limits());
    }

    Analysis analyze(Scope scope, PackageContents p) {
        String tenant = scope.tenantId();
        Map<String, Dashboard> lidos = new LinkedHashMap<>();
        List<PackageReport.DashboardItem> itens = new ArrayList<>();
        int migracoes = 0;
        Set<String> usados = new LinkedHashSet<>();
        for (Map.Entry<String, String> e : p.dashboards().entrySet()) {
            String file = "dashboards/" + e.getKey() + ".json";
            int versao = JSON.readTree(e.getValue()).path("schemaVersion").asInt(0);
            Dashboard d;
            try {
                d = format.read(e.getValue());
            } catch (InvalidDocumentException ex) {
                throw new InvalidDocumentException(PackageException.DASHBOARD_INVALID, Map.of("entry", file, "cause", ex.code()),
                        ex.violations());
            }
            if (versao < format.currentVersion()) {
                migracoes++;
            }
            lidos.put(e.getKey(), d);
            usados.addAll(DashboardService.datasetsOf(d));
            Optional<DashboardDraft> existente = dashboardStore.find(tenant, e.getKey());
            itens.add(new PackageReport.DashboardItem(e.getKey(), d.getName(), versao, existente.isPresent() ? "conflict" : "new",
                    existente.map(DashboardDraft::name).orElse(null)));
        }
        boolean podeCriar = datasets.canAuthor(scope);
        List<PackageReport.DatasetItem> defs = new ArrayList<>();
        for (Map.Entry<String, JsonNode> e : p.datasets().entrySet()) {
            String conexao = e.getValue().path("connection").asString(null);
            boolean semConexao = conexao != null && connections != null && connections.find(tenant, conexao).isEmpty();
            String status = datasets.resolve(tenant, e.getKey()).isPresent() ? "exists" : podeCriar ? "create" : "not-allowed";
            defs.add(new PackageReport.DatasetItem(e.getKey(), status, conexao, semConexao));
        }
        List<String> ausentes = usados.stream()
                .filter(k -> !p.datasets().containsKey(k) && datasets.resolve(tenant, k).isEmpty()).toList();
        List<PackageReport.AssetItem> recursos = new ArrayList<>();
        for (PackageAsset a : p.assets().values()) {
            String sha = sha256(a.content());
            String status = assets.find(tenant, a.id()).map(x -> x.sha256().equals(sha) ? "same" : "renamed").orElse("new");
            recursos.add(new PackageReport.AssetItem(a.id(), a.mediaType(), a.content().length, status));
        }
        PackageReport report = new PackageReport(p.formatVersion(), p.editorVersion(), p.exportedAt(), itens, defs, ausentes, recursos,
                migracoes);
        return new Analysis(p, lidos, report);
    }

    // ---------------------------------------------------------------------------------------------

    PackageLimits limits() {
        return new PackageLimits(installation.get(SettingsCatalog.PACKAGES_MAX_SIZE).bytes(),
                installation.get(SettingsCatalog.PACKAGES_MAX_ENTRIES),
                installation.get(SettingsCatalog.PACKAGES_MAX_UNCOMPRESSED_SIZE).bytes(),
                installation.get(SettingsCatalog.PACKAGES_MAX_COMPRESSION_RATIO));
    }

    void requireAdmin(Scope scope, tech.integrall.archboard.core.configuracao.SettingKey<Boolean> enabled) {
        if (!scope.hasRole(Roles.DASH_ADMIN)) {
            throw new PermissionDeniedException("MANAGE", RESOURCE);
        }
        if (!settings.get(scope.tenantId(), enabled)) {
            throw new PackageException(PackageException.DISABLED, Map.of("setting", enabled.key()));
        }
    }

    void record(Scope scope, String type, Map<String, Object> details) {
        audit.record(new AuditEvent(type, scope.tenantId(), scope.userId(), clock.instant(), RESOURCE, null, details));
    }

    static String sha256(byte[] content) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(content));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
