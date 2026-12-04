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
    private final PackageImportStore importStore;
    private final DashboardFormat format;
    private final TenantSettings settings;
    private final InstallationSettings installation;
    private final AuditSink audit;
    private final Clock clock;

    /**
     * @param connections pode ser {@code null}: sem loja de conexões, o relatório não confere a conexão dos datasets
     * @param importStore pode ser {@code null}: a importação responde {@code package.import.unavailable} (ADR-028, item 3)
     */
    public PackageService(DashboardStore dashboardStore, DashboardService dashboards, DatasetService datasets, ConnectionStore connections,
                          AssetStore assets, PackageImportStore importStore, DashboardFormat format, TenantSettings settings,
                          InstallationSettings installation, AuditSink audit, Clock clock) {
        this.importStore = importStore;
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
    // Importação (C.4, ADR-028)

    /** Escolhas aceitas para um painel do pacote. */
    public static final String COPY = "copy";
    public static final String REPLACE = "replace";
    public static final String SKIP = "skip";

    /**
     * Analisa de novo o ZIP recebido e grava, tudo ou nada, o que as escolhas decidem. Painel novo é criado com o id
     * do pacote (ou ignorado com {@code skip}); painel em conflito exige {@code copy}, {@code replace} ou {@code skip}.
     *
     * @param choices id do painel no pacote para a escolha
     */
    public PackageImportResult importPackage(Scope scope, InputStream in, Map<String, String> choices) {
        requireAdmin(scope, SettingsCatalog.PACKAGES_IMPORT_ENABLED);
        if (importStore == null) {
            throw new PackageException(PackageException.IMPORT_UNAVAILABLE, Map.of());
        }
        Analysis a = analyze(scope, read(in));
        java.time.Instant agora = clock.instant();
        String tenant = scope.tenantId();

        // Arquivos: mesmo conteúdo é reaproveitado; mesmo id com outro conteúdo ganha id novo (ADR-028, item 5).
        Map<String, String> renomeados = new LinkedHashMap<>();
        List<PackageImportBatch.AssetWrite> novosArquivos = new ArrayList<>();
        for (PackageReport.AssetItem item : a.report().assets()) {
            PackageAsset pa = a.contents().assets().get(item.id());
            if ("same".equals(item.status())) {
                continue;
            }
            String id = "renamed".equals(item.status()) ? java.util.UUID.randomUUID().toString() : item.id();
            if (!id.equals(item.id())) {
                renomeados.put(item.id(), id);
            }
            String nome = pa.path().substring("assets/".length());
            novosArquivos.add(new PackageImportBatch.AssetWrite(new StoredAsset(id, nome, pa.mediaType(), pa.content().length,
                    sha256(pa.content()), agora, scope.userId()), pa.content()));
        }

        List<DashboardDraft> inserts = new ArrayList<>();
        List<DashboardDraft> replacements = new ArrayList<>();
        List<String> criados = new ArrayList<>();
        List<String> substituidos = new ArrayList<>();
        Map<String, String> copias = new LinkedHashMap<>();
        List<String> ignorados = new ArrayList<>();
        for (PackageReport.DashboardItem item : a.report().dashboards()) {
            String escolha = choices == null ? null : choices.get(item.id());
            boolean conflito = "conflict".equals(item.status());
            if (SKIP.equals(escolha)) {
                ignorados.add(item.id());
                continue;
            }
            if (conflito ? !COPY.equals(escolha) && !REPLACE.equals(escolha) : escolha != null && !COPY.equals(escolha)) {
                throw new PackageException(PackageException.CHOICE_INVALID, Map.of("dashboard", item.id(),
                        "allowed", conflito ? List.of(COPY, REPLACE, SKIP) : List.of(COPY, SKIP)));
            }
            Dashboard d = a.dashboards().get(item.id());
            trocarArquivos(d, renomeados);
            dashboards.checkTenantRules(scope, d);
            if (conflito && REPLACE.equals(escolha)) {
                DashboardDraft atual = dashboardStore.find(tenant, item.id()).orElseThrow();
                d.setId(item.id());
                replacements.add(new DashboardDraft(item.id(), d.getName(), format.write(d), atual.createdAt(), atual.createdBy(), agora,
                        scope.userId(), atual.activeReleaseId()));
                substituidos.add(item.id());
            } else {
                String id = conflito || COPY.equals(escolha) ? java.util.UUID.randomUUID().toString() : item.id();
                d.setId(id);
                inserts.add(new DashboardDraft(id, d.getName(), format.write(d), agora, scope.userId(), agora, scope.userId(), null));
                if (id.equals(item.id())) {
                    criados.add(id);
                } else {
                    copias.put(item.id(), id);
                }
            }
        }

        List<PackageImportBatch.DatasetWrite> defs = new ArrayList<>();
        for (PackageReport.DatasetItem item : a.report().datasets()) {
            if ("create".equals(item.status())) {
                var def = datasets.prepare(scope, a.contents().datasets().get(item.key()));
                defs.add(new PackageImportBatch.DatasetWrite(def.key(), def.document().toString(), scope.userId(), agora));
            }
        }

        importStore.importAll(tenant, new PackageImportBatch(inserts, replacements, defs, novosArquivos));
        PackageImportResult r = new PackageImportResult(criados, substituidos, copias, ignorados,
                defs.stream().map(PackageImportBatch.DatasetWrite::key).toList(),
                novosArquivos.stream().map(w -> w.asset().id()).toList(), renomeados);
        Map<String, Object> det = new LinkedHashMap<>();
        det.put("created", r.created());
        det.put("replaced", r.replaced());
        det.put("copies", r.copies());
        det.put("skipped", r.skipped());
        det.put("datasetsCreated", r.datasetsCreated());
        det.put("assetsCreated", r.assetsCreated().size());
        record(scope, AuditEventTypes.PACKAGE_IMPORTED, det);
        return r;
    }

    /** Aponta os widgets {@code image} para o id novo dos arquivos renomeados. */
    private static void trocarArquivos(Dashboard d, Map<String, String> renomeados) {
        if (renomeados.isEmpty() || d.getWidgets() == null) {
            return;
        }
        for (var w : d.getWidgets()) {
            if (AssetService.IMAGE_WIDGET.equals(w.getType()) && w.getProps() != null
                    && w.getProps().get("asset") instanceof String id && renomeados.containsKey(id)) {
                w.getProps().put("asset", renomeados.get(id));
            }
        }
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
