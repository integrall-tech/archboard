package tech.integrall.archboard.core.pacotes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.arquivos.InMemoryAssetStore;
import tech.integrall.archboard.core.arquivos.StoredAsset;
import tech.integrall.archboard.core.auditoria.AuditEventTypes;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.InMemoryConnectionStore;
import tech.integrall.archboard.core.dados.InMemoryDatasetStore;
import tech.integrall.archboard.core.dados.catalogo.DatasetService;
import tech.integrall.archboard.core.erro.InvalidDocumentException;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.armazenamento.InMemoryDashboardStore;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.permissao.Roles;
import tools.jackson.databind.json.JsonMapper;

/** Exportar e analisar pacotes (spec packaging; ADR-012, adendo; ADR-028). */
class PackageServiceTest {

    static final JsonMapper JSON = JsonMapper.builder().build();
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13};

    final Clock relogio = Clock.fixed(Instant.parse("2026-12-04T12:00:00Z"), ZoneOffset.UTC);
    final RecordingAuditSink auditoria = new RecordingAuditSink();
    final RolePermissionEvaluator permissoes = new RolePermissionEvaluator();
    final InstallationSettings instalacao = InstallationSettings.from(Map.of("settings.cache-ttl", "0s"));
    final TenantSettings cfg = new TenantSettings(new DefaultSettingsProvider(new InMemoryTenantSettingStore(), instalacao, relogio),
            instalacao, permissoes, auditoria, relogio, List.of());
    final InMemoryDatasetStore datasetStore = new InMemoryDatasetStore();
    final DatasetService catalogo = new DatasetService(datasetStore, List.of(), (t, k) -> Optional.empty(), permissoes, cfg, auditoria, relogio);
    final InMemoryDashboardStore paineisStore = new InMemoryDashboardStore();
    final DashboardService paineis = new DashboardService(paineisStore, permissoes, auditoria, new DashboardFormat(), cfg, relogio,
            List.of(catalogo));
    final InMemoryAssetStore arquivos = new InMemoryAssetStore();
    final InMemoryConnectionStore conexoes = new InMemoryConnectionStore();
    final InMemoryPackageImportStore importacao = new InMemoryPackageImportStore(paineisStore, datasetStore, arquivos);
    final PackageService servico = new PackageService(paineisStore, paineis, catalogo, conexoes, arquivos, importacao, new DashboardFormat(), cfg,
            instalacao, auditoria, relogio);

    final Scope admin1 = new Scope("t1", "root", Set.of(Roles.DASH_ADMIN), Map.of());
    final Scope admin2 = new Scope("t2", "raiz", Set.of(Roles.DASH_ADMIN), Map.of());
    final Scope plataforma = new Scope("t1", "ops", Set.of(Roles.PLATFORM_ADMIN), Map.of());
    final Scope autor = new Scope("t1", "ana", Set.of(Roles.DASH_AUTHOR), Map.of());

    static String painel(String asset) {
        return "{\"schemaVersion\": 1, \"name\": \"Telão de vendas\","
                + " \"layout\": {\"mode\": \"grid\", \"columns\": 24, \"rowHeight\": 16, \"gap\": 8, \"breakpoints\": {}},"
                + " \"widgets\": ["
                + "{\"id\": \"w1\", \"type\": \"kpi-card\", \"typeVersion\": 1, \"placement\": {\"lg\": {\"x\": 0, \"y\": 0, \"w\": 6, \"h\": 3}},"
                + " \"data\": {\"dataset\": \"vendas.total\"}},"
                + "{\"id\": \"w2\", \"type\": \"kpi-card\", \"typeVersion\": 1, \"placement\": {\"lg\": {\"x\": 6, \"y\": 0, \"w\": 6, \"h\": 3}},"
                + " \"data\": {\"dataset\": \"plat.metas\"}},"
                + "{\"id\": \"w3\", \"type\": \"image\", \"typeVersion\": 1, \"placement\": {\"lg\": {\"x\": 12, \"y\": 0, \"w\": 6, \"h\": 3}},"
                + " \"props\": {\"asset\": \"" + asset + "\"}}]}";
    }

    static String estatico(String key) {
        // Dataset estático da plataforma só pode ser global.
        String escopo = key.startsWith("plat.") ? "global" : "required";
        return "{\"key\": \"" + key + "\", \"name\": \"" + key + "\", \"type\": \"static\", \"scope\": {\"tenant\": \"" + escopo + "\"},"
                + " \"output\": [{\"field\": \"total\", \"type\": \"number\", \"role\": \"measure\"}], \"definition\": {\"rows\": [{\"total\": 1}]}}";
    }

    String prepararT1() {
        catalogo.save(plataforma, JSON.readTree(estatico("vendas.total")));
        catalogo.savePlatform(plataforma, JSON.readTree(estatico("plat.metas")));
        arquivos.save("t1", new StoredAsset("logo", "logo.png", "image/png", PNG.length, PackageService.sha256(PNG), relogio.instant(), "root"), PNG);
        return paineis.create(admin1, painel("logo")).id();
    }

    static Map<String, String> entradas(byte[] zip) throws IOException {
        Map<String, String> out = new java.util.TreeMap<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                out.put(e.getName(), new String(z.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return out;
    }

    // Cenário "Conteúdo do pacote": manifesto, painéis, datasets do tenant sem segredo, recursos usados.
    @Test
    void exportaSoODoTenantSemConexoesNemDados() throws IOException {
        String id = prepararT1();
        PackageService.ExportedPackage p = servico.export(admin1, List.of(id));
        assertThat(p.fileName()).isEqualTo("archboard-paineis-2026-12-04.zip");
        Map<String, String> e = entradas(p.content());
        assertThat(e).containsOnlyKeys("manifest.json", "dashboards/" + id + ".json", "datasets/vendas.total.json", "assets/logo.png");
        assertThat(JSON.readTree(e.get("manifest.json")).path("format").asString()).isEqualTo("archboard-package");
        assertThat(e.get("manifest.json")).doesNotContain("plat.metas");
        assertThat(auditoria.types()).contains(AuditEventTypes.PACKAGE_EXPORTED);
    }

    @Test
    void analiseEmOutroTenantENoMesmo() {
        String id = prepararT1();
        byte[] zip = servico.export(admin1, List.of(id)).content();

        // Outro tenant: painel novo, dataset a criar (com autoria do tenant), arquivo novo.
        cfg.set(admin2, "datasets.authoring", JSON.valueToTree("tenant-admin"));
        PackageReport r2 = servico.analyze(admin2, new ByteArrayInputStream(zip));
        assertThat(r2.dashboards()).singleElement().satisfies(d -> {
            assertThat(d.id()).isEqualTo(id);
            assertThat(d.status()).isEqualTo("new");
        });
        assertThat(r2.datasets()).singleElement().satisfies(d -> assertThat(d.status()).isEqualTo("create"));
        assertThat(r2.missingDatasets()).isEmpty();
        assertThat(r2.assets()).singleElement().satisfies(a -> assertThat(a.status()).isEqualTo("new"));
        assertThat(r2.migrations()).isZero();

        // Mesmo tenant (cenário "Reimportação do mesmo pacote"): conflito, dataset existe, arquivo igual.
        PackageReport r1 = servico.analyze(admin1, new ByteArrayInputStream(zip));
        assertThat(r1.dashboards()).singleElement().satisfies(d -> {
            assertThat(d.status()).isEqualTo("conflict");
            assertThat(d.existingName()).isEqualTo("Telão de vendas");
        });
        assertThat(r1.datasets()).singleElement().satisfies(d -> assertThat(d.status()).isEqualTo("exists"));
        assertThat(r1.assets()).singleElement().satisfies(a -> assertThat(a.status()).isEqualTo("same"));
        // Nada foi gravado pela análise.
        assertThat(paineisStore.list("t2")).isEmpty();
    }

    // Cenário "Arquivo com o mesmo id e outro conteúdo", na análise.
    @Test
    void arquivoComMesmoIdEOutroConteudoEhRenomeado() {
        String id = prepararT1();
        byte[] zip = servico.export(admin1, List.of(id)).content();
        byte[] outro = PNG.clone();
        outro[11] = 99;
        arquivos.save("t2", new StoredAsset("logo", "logo.png", "image/png", outro.length, PackageService.sha256(outro), relogio.instant(), "x"), outro);
        PackageReport r = servico.analyze(admin2, new ByteArrayInputStream(zip));
        assertThat(r.assets()).singleElement().satisfies(a -> assertThat(a.status()).isEqualTo("renamed"));
        // Sem autoria de datasets no t2: não cria; plat.metas existe na plataforma.
        assertThat(r.datasets()).singleElement().satisfies(d -> assertThat(d.status()).isEqualTo("not-allowed"));
    }

    @Test
    void datasetAusenteConexaoAusenteEPainelInvalido() throws IOException {
        String manifesto = "{\"format\": \"archboard-package\", \"formatVersion\": 1, \"editorVersion\": \"0.7.0\","
                + " \"dashboards\": [{\"id\": \"p1\", \"name\": \"X\", \"schemaVersion\": 1}], \"datasets\": [\"erp.vendas\"], \"assets\": []}";
        String doc = painel("nada").replace("plat.metas", "nao.existe");
        byte[] ok = zip(Map.of("manifest.json", manifesto, "dashboards/p1.json", doc,
                "datasets/erp.vendas.json", "{\"key\": \"erp.vendas\", \"type\": \"sql\", \"connection\": \"erp\"}"));
        PackageReport r = servico.analyze(admin2, new ByteArrayInputStream(ok));
        assertThat(r.missingDatasets()).containsExactly("nao.existe", "vendas.total");
        assertThat(r.datasets()).singleElement().satisfies(d -> {
            assertThat(d.connection()).isEqualTo("erp");
            assertThat(d.connectionMissing()).isTrue();
        });
        byte[] ruim = zip(Map.of("manifest.json", manifesto, "dashboards/p1.json", "{\"schemaVersion\": 1}",
                "datasets/erp.vendas.json", "{}"));
        assertThatThrownBy(() -> servico.analyze(admin2, new ByteArrayInputStream(ruim)))
                .isInstanceOfSatisfying(InvalidDocumentException.class, e -> {
                    assertThat(e.code()).isEqualTo(PackageException.DASHBOARD_INVALID);
                    assertThat(e.params()).containsEntry("entry", "dashboards/p1.json");
                });
    }

    @Test
    void soAdminEComOParametroLigado() {
        String id = prepararT1();
        assertThatThrownBy(() -> servico.export(autor, List.of(id))).isInstanceOf(PermissionDeniedException.class);
        cfg.set(admin1, "packages.export-enabled", JSON.valueToTree(false));
        assertThatThrownBy(() -> servico.export(admin1, List.of(id))).isInstanceOfSatisfying(PackageException.class,
                e -> assertThat(e.code()).isEqualTo(PackageException.DISABLED));
        cfg.set(admin1, "packages.import-enabled", JSON.valueToTree(false));
        assertThatThrownBy(() -> servico.analyze(admin1, new ByteArrayInputStream(new byte[0]))).isInstanceOfSatisfying(PackageException.class,
                e -> assertThat(e.code()).isEqualTo(PackageException.DISABLED));
    }

    // Importação (C.4, ADR-028).

    @Test
    void importaEmOutroTenantComIdPreservadoEDepoisEhConflito() {
        String id = prepararT1();
        byte[] zip = servico.export(admin1, List.of(id)).content();
        cfg.set(admin2, "datasets.authoring", JSON.valueToTree("tenant-admin"));
        PackageImportResult r = servico.importPackage(admin2, new ByteArrayInputStream(zip), Map.of());
        assertThat(r.created()).containsExactly(id);
        assertThat(r.datasetsCreated()).containsExactly("vendas.total");
        assertThat(r.assetsCreated()).containsExactly("logo");
        assertThat(paineisStore.find("t2", id)).isPresent();
        assertThat(arquivos.content("t2", "logo")).get().isEqualTo(PNG);
        assertThat(auditoria.types()).contains(AuditEventTypes.PACKAGE_IMPORTED);
        // Cenário "Reimportação do mesmo pacote".
        assertThat(servico.analyze(admin2, new ByteArrayInputStream(zip)).dashboards().get(0).status()).isEqualTo("conflict");
    }

    // Cenário "Conflito de painel": cópia, substituir ou ignorar.
    @Test
    void conflitoExigeEscolhaECadaUmaFazOQueDiz() {
        String id = prepararT1();
        byte[] zip = servico.export(admin1, List.of(id)).content();
        paineis.create(admin1, painel("logo").replace("Telão de vendas", "Outro"));
        assertThatThrownBy(() -> servico.importPackage(admin1, new ByteArrayInputStream(zip), Map.of()))
                .isInstanceOfSatisfying(PackageException.class, e -> assertThat(e.code()).isEqualTo(PackageException.CHOICE_INVALID));
        int antes = paineisStore.list("t1").size();

        PackageImportResult copia = servico.importPackage(admin1, new ByteArrayInputStream(zip), Map.of(id, "copy"));
        String novo = copia.copies().get(id);
        assertThat(novo).isNotEqualTo(id);
        assertThat(paineisStore.list("t1")).hasSize(antes + 1);

        PackageImportResult ignorar = servico.importPackage(admin1, new ByteArrayInputStream(zip), Map.of(id, "skip"));
        assertThat(ignorar.skipped()).containsExactly(id);
        assertThat(paineisStore.list("t1")).hasSize(antes + 1);

        PackageImportResult substituir = servico.importPackage(admin1, new ByteArrayInputStream(zip), Map.of(id, "replace"));
        assertThat(substituir.replaced()).containsExactly(id);
        assertThat(paineisStore.find("t1", id)).get().satisfies(d -> {
            assertThat(d.updatedBy()).isEqualTo("root");
            assertThat(d.createdBy()).isEqualTo("root");
        });
    }

    // Cenário "Arquivo com o mesmo id e outro conteúdo".
    @Test
    void arquivoRenomeadoEWidgetApontaParaONovo() {
        String id = prepararT1();
        byte[] zip = servico.export(admin1, List.of(id)).content();
        byte[] outro = PNG.clone();
        outro[11] = 99;
        arquivos.save("t2", new StoredAsset("logo", "logo.png", "image/png", outro.length, PackageService.sha256(outro), relogio.instant(), "x"), outro);
        PackageImportResult r = servico.importPackage(admin2, new ByteArrayInputStream(zip), Map.of());
        String novoId = r.renamedAssets().get("logo");
        assertThat(novoId).isNotNull().isNotEqualTo("logo");
        assertThat(arquivos.content("t2", novoId)).get().isEqualTo(PNG);
        assertThat(arquivos.content("t2", "logo")).get().isEqualTo(outro);
        assertThat(paineisStore.find("t2", id).orElseThrow().documentJson()).contains(novoId).doesNotContain("\"logo\"");
        // Sem autoria de datasets no t2: o dataset do pacote não é criado.
        assertThat(r.datasetsCreated()).isEmpty();
    }

    // Cenário "Instalação sem PackageImportStore".
    @Test
    void semLojaDeImportacaoSoAnalisa() {
        String id = prepararT1();
        byte[] zip = servico.export(admin1, List.of(id)).content();
        PackageService semLoja = new PackageService(paineisStore, paineis, catalogo, conexoes, arquivos, null, new DashboardFormat(), cfg,
                instalacao, auditoria, relogio);
        assertThat(semLoja.analyze(admin2, new ByteArrayInputStream(zip)).dashboards()).hasSize(1);
        assertThatThrownBy(() -> semLoja.importPackage(admin2, new ByteArrayInputStream(zip), Map.of()))
                .isInstanceOfSatisfying(PackageException.class, e -> assertThat(e.code()).isEqualTo(PackageException.IMPORT_UNAVAILABLE));
    }

    static byte[] zip(Map<String, String> entradas) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            for (Map.Entry<String, String> e : new java.util.TreeMap<>(entradas).entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
        return out.toByteArray();
    }
}
