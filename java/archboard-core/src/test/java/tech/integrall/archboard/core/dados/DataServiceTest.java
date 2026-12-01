package tech.integrall.archboard.core.dados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.cache.InMemoryCacheStore;
import tech.integrall.archboard.core.dados.catalogo.CatalogEntry;
import tech.integrall.archboard.core.dados.catalogo.DatasetCatalogException;
import tech.integrall.archboard.core.dados.catalogo.DatasetOrigin;
import tech.integrall.archboard.core.dados.catalogo.DatasetService;
import tech.integrall.archboard.core.dados.definicao.DatasetType;
import tech.integrall.archboard.core.dados.definicao.OutputField;
import tech.integrall.archboard.core.dados.definicao.ParamSpec;
import tech.integrall.archboard.core.dados.definicao.ParamType;
import tech.integrall.archboard.core.dados.definicao.ScopeRule;
import tech.integrall.archboard.core.dados.definicao.TenantRule;
import tech.integrall.archboard.core.dados.execucao.DataQueryException;
import tech.integrall.archboard.core.dados.execucao.DatasetContract;
import tech.integrall.archboard.core.dados.execucao.DatasetProvider;
import tech.integrall.archboard.core.dados.execucao.DatasetQuery;
import tech.integrall.archboard.core.dados.execucao.DatasetResult;
import tech.integrall.archboard.core.dados.execucao.FieldInfo;
import tech.integrall.archboard.core.dados.execucao.ProviderDatasetExecutor;
import tech.integrall.archboard.core.dados.execucao.StaticDatasetExecutor;
import tech.integrall.archboard.core.erro.InvalidDocumentException;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;
import tech.integrall.archboard.core.painel.armazenamento.DashboardRelease;
import tech.integrall.archboard.core.painel.armazenamento.InMemoryDashboardStore;
import tech.integrall.archboard.core.painel.armazenamento.ReleaseTarget;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.permissao.Roles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Spec data-access pelo núcleo, sem banco: os sete passos com datasets {@code static} e {@code provider}. */
class DataServiceTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private final Clock relogio = Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), ZoneOffset.UTC);
    private final RecordingAuditSink auditoria = new RecordingAuditSink();
    private final InMemoryTenantSettingStore parametros = new InMemoryTenantSettingStore();
    private final InstallationSettings instalacao = InstallationSettings.from(Map.of("settings.cache-ttl", "0s"));
    private final RolePermissionEvaluator permissoes = new RolePermissionEvaluator();
    private final TenantSettings configuracao = new TenantSettings(new DefaultSettingsProvider(parametros, instalacao, relogio),
            instalacao, permissoes, auditoria, relogio, List.of());
    private final InMemoryDatasetStore datasets = new InMemoryDatasetStore();

    private final AtomicInteger execucoesDoProvider = new AtomicInteger();
    /** Escopo que o provider recebeu por último (link de exibição: o fixo do link). */
    private volatile Scope ultimoEscopo;
    private volatile CountDownLatch segurarProvider;

    /** Metas por vendedor, como um adaptador de ERP faria: filtra pelo escopo que recebe. */
    private final DatasetProvider metas = new DatasetProvider() {
        @Override
        public String key() {
            return "metas.vendedor";
        }

        @Override
        public DatasetContract contract() {
            return new DatasetContract("Metas por vendedor", List.of(new ParamSpec("mes", ParamType.STRING, false)),
                    List.of(new OutputField("vendedor", "string", "dimension", null, null),
                            new OutputField("meta", "number", "measure", "BRL", "currency")),
                    ScopeRule.tenantOnly());
        }

        @Override
        public DatasetResult execute(DatasetQuery query, Scope scope) {
            execucoesDoProvider.incrementAndGet();
            ultimoEscopo = scope;
            CountDownLatch l = segurarProvider;
            if (l != null) {
                try {
                    l.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            return new DatasetResult(List.of(new FieldInfo("vendedor", "string", null), new FieldInfo("meta", "number", "BRL")),
                    List.of(Map.of("vendedor", scope.tenantId() + "/" + scope.userId(), "meta", 1000)), false);
        }
    };

    private final DatasetService catalogo = new DatasetService(datasets, List.of(metas), (t, k) -> Optional.empty(),
            permissoes, configuracao, auditoria, relogio);
    private final InMemoryDashboardStore loja = new InMemoryDashboardStore();
    private final DashboardService paineis = new DashboardService(loja, permissoes, auditoria,
            new DashboardFormat(), configuracao, relogio, List.of(catalogo));
    private final DataService dados = new DataService(paineis, new DashboardFormat(), catalogo,
            Map.of(DatasetType.STATIC, new StaticDatasetExecutor(), DatasetType.PROVIDER, new ProviderDatasetExecutor(List.of(metas))),
            permissoes, configuracao, new InMemoryCacheStore(relogio), auditoria, relogio);

    private static Scope escopo(String tenant, String user, Map<String, Object> atributos, String... papeis) {
        return new Scope(tenant, user, Set.of(papeis), atributos);
    }

    private final Scope plataforma = escopo("tenant-a", "root", Map.of(), Roles.PLATFORM_ADMIN);
    private final Scope publicador = escopo("tenant-a", "ana", Map.of(), Roles.DASH_PUBLISHER);

    private static JsonNode json(String s) {
        return MAPPER.readTree(s);
    }

    private static String painel(String... widgets) {
        StringBuilder w = new StringBuilder();
        for (int i = 0; i < widgets.length; i++) {
            w.append(i == 0 ? "" : ",").append("{\"id\": \"w").append(i + 1).append("\", \"type\": \"ranking\", \"typeVersion\": 1,"
                    + " \"placement\": {\"lg\": {\"x\": 0, \"y\": 0, \"w\": 6, \"h\": 3}}, \"data\": {\"dataset\": \"")
                    .append(widgets[i]).append("\"}}");
        }
        return "{\"schemaVersion\": 1, \"name\": \"Teste\", \"layout\": {\"mode\": \"grid\", \"columns\": 24,"
                + " \"rowHeight\": 16, \"gap\": 8, \"breakpoints\": {}}, \"widgets\": [" + w + "]}";
    }

    private void estatico(String key, int linhas, String tenantRule) {
        StringBuilder rows = new StringBuilder();
        for (int i = 0; i < linhas; i++) {
            rows.append(i == 0 ? "" : ",").append("{\"n\": ").append(i).append("}");
        }
        catalogo.save(plataforma, json("{\"key\": \"" + key + "\", \"name\": \"" + key + "\", \"type\": \"static\","
                + " \"scope\": {\"tenant\": \"" + tenantRule + "\"}, \"definition\": {\"rows\": [" + rows + "]}}"));
    }

    @Test
    void widgetPedeDadosDoPainelEmEdicao() {
        estatico("fixo.lista", 3, "required");
        DashboardDraft d = paineis.create(publicador, painel("fixo.lista"));

        DataResponse r = dados.query(publicador, new DataRequest(null, d.id(), "w1", "fixo.lista", null));

        assertThat(r.rows()).hasSize(3);
        assertThat(r.meta().truncated()).isFalse();
        assertThat(r.meta().generatedAt()).isEqualTo(relogio.instant());
    }

    // Cenário: Dataset não referenciado pelo painel.
    @Test
    void datasetQueOPainelNaoUsaResponde403() {
        estatico("fixo.lista", 1, "required");
        estatico("fixo.segredo", 1, "required");
        DashboardDraft d = paineis.create(publicador, painel("fixo.lista"));

        assertThatThrownBy(() -> dados.query(publicador, new DataRequest(null, d.id(), "w1", "fixo.segredo", null)))
                .isInstanceOfSatisfying(DataQueryException.class,
                        e -> assertThat(e.code()).isEqualTo(DataQueryException.DATASET_NOT_REFERENCED));
        assertThatThrownBy(() -> dados.query(publicador, new DataRequest(null, d.id(), "w9", "fixo.lista", null)))
                .isInstanceOfSatisfying(DataQueryException.class,
                        e -> assertThat(e.code()).isEqualTo(DataQueryException.WIDGET_NOT_FOUND));
    }

    // Cenário: Cliente tenta informar o tenant.
    @Test
    void tenantNoCorpoResponde400() {
        estatico("fixo.lista", 1, "required");
        DashboardDraft d = paineis.create(publicador, painel("fixo.lista"));

        assertThatThrownBy(() -> dados.query(publicador,
                new DataRequest(null, d.id(), "w1", "fixo.lista", json("{\"tenantId\": \"tenant-b\"}"))))
                .isInstanceOfSatisfying(DataQueryException.class,
                        e -> assertThat(e.code()).isEqualTo(DataQueryException.PARAM_RESERVED));
    }

    // Cenário: Limite de linhas e limite efetivo.
    @Test
    void limiteEfetivoEOMenorEntreDatasetETenantETruncaMarcando() {
        estatico("fixo.grande", 10, "required");
        parametros.save("tenant-a", "data.max-rows", "4", "admin", Instant.EPOCH);
        DashboardDraft d = paineis.create(publicador, painel("fixo.grande"));

        DataResponse r = dados.query(publicador, new DataRequest(null, d.id(), "w1", "fixo.grande", null));

        assertThat(r.rows()).hasSize(4);
        assertThat(r.meta().truncated()).isTrue();
    }

    // Cenário: Provider do hospedeiro.
    @Test
    void providerApareceNoCatalogoComOContratoDoBean() {
        List<CatalogEntry> lista = catalogo.list(publicador);

        assertThat(lista).filteredOn(e -> e.definition().key().equals("metas.vendedor")).singleElement().satisfies(e -> {
            assertThat(e.origin()).isEqualTo(DatasetOrigin.PROVIDER);
            assertThat(e.definition().name()).isEqualTo("Metas por vendedor");
            assertThat(e.definition().output()).extracting(OutputField::field).containsExactly("vendedor", "meta");
            assertThat(e.definition().param("mes")).isPresent();
        });
    }

    @Test
    void providerRecebeOEscopoResolvido() {
        DashboardDraft d = paineis.create(publicador, painel("metas.vendedor"));

        DataResponse r = dados.query(publicador, new DataRequest(null, d.id(), "w1", "metas.vendedor", null));

        assertThat(r.rows()).singleElement().satisfies(row -> assertThat(row).containsEntry("vendedor", "tenant-a/ana"));
    }

    @Test
    void segundaChamadaVemDoCacheEEscopoDiferenteNaoCompartilha() {
        DashboardDraft d = paineis.create(publicador, painel("metas.vendedor"));
        Scope outro = escopo("tenant-a", "bruno", Map.of(), Roles.DASH_PUBLISHER);

        assertThat(dados.query(publicador, new DataRequest(null, d.id(), "w1", "metas.vendedor", null)).meta().cached()).isFalse();
        assertThat(dados.query(publicador, new DataRequest(null, d.id(), "w1", "metas.vendedor", null)).meta().cached()).isTrue();
        assertThat(dados.query(outro, new DataRequest(null, d.id(), "w1", "metas.vendedor", null)).meta().cached()).isFalse();
        assertThat(execucoesDoProvider.get()).isEqualTo(2);
    }

    @Test
    void chamadasIguaisSimultaneasCompartilhamUmaExecucao() throws Exception {
        DashboardDraft d = paineis.create(publicador, painel("metas.vendedor"));
        segurarProvider = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Future<DataResponse>> futuros = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                futuros.add(pool.submit(() -> dados.query(publicador, new DataRequest(null, d.id(), "w1", "metas.vendedor", null))));
            }
            Thread.sleep(300);
            segurarProvider.countDown();
            for (Future<DataResponse> f : futuros) {
                assertThat(f.get(5, TimeUnit.SECONDS).rows()).hasSize(1);
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(execucoesDoProvider.get()).isEqualTo(1);
    }

    // Cenário: Consulta registrada — com sucesso ou erro.
    @Test
    void auditoriaRegistraSucessoEErro() {
        estatico("fixo.lista", 2, "required");
        DashboardDraft d = paineis.create(publicador, painel("fixo.lista"));

        dados.query(publicador, new DataRequest(null, d.id(), "w1", "fixo.lista", null));
        assertThatThrownBy(() -> dados.query(publicador,
                new DataRequest(null, d.id(), "w1", "fixo.lista", json("{\"userId\": \"x\"}"))));

        List<AuditEvent> consultas = auditoria.events().stream().filter(e -> e.type().equals(DataService.AUDIT_TYPE)).toList();
        assertThat(consultas).hasSize(2);
        assertThat(consultas.get(0).details()).containsEntry("result", "ok").containsEntry("rows", 2)
                .containsEntry("dataset", "fixo.lista").containsEntry("widgetId", "w1").containsKey("durationMs");
        assertThat(consultas.get(1).details()).containsEntry("result", DataQueryException.PARAM_RESERVED);
        assertThat(consultas.get(0).tenantId()).isEqualTo("tenant-a");
        assertThat(consultas.get(0).userId()).isEqualTo("ana");
    }

    @Test
    void visualizadorConsultaPelaPublicacaoQueOAlcanca() {
        estatico("fixo.lista", 1, "required");
        DashboardDraft d = paineis.create(publicador, painel("fixo.lista"));
        DashboardRelease r = paineis.publish(publicador, d.id(), List.of(new ReleaseTarget("home", Roles.DASH_VIEWER, null)));
        Scope visualizador = escopo("tenant-a", "vera", Map.of(), Roles.DASH_VIEWER);

        assertThat(dados.query(visualizador, new DataRequest(r.id(), null, "w1", "fixo.lista", null)).rows()).hasSize(1);
        assertThatThrownBy(() -> dados.query(visualizador, new DataRequest(null, d.id(), "w1", "fixo.lista", null)))
                .as("rascunho é só para autores").isInstanceOf(PermissionDeniedException.class);
    }

    // Cenário: Dataset sem regra de tenant — a publicação é recusada e nomeia o dataset.
    @Test
    void publicacaoComDatasetSemRegraDeTenantERecusadaNomeandoODataset() {
        estatico("fixo.solto", 1, "none");
        DashboardDraft d = paineis.create(publicador, painel("fixo.solto"));

        assertThatThrownBy(() -> paineis.publish(publicador, d.id(), List.of()))
                .isInstanceOfSatisfying(InvalidDocumentException.class, e -> {
                    assertThat(e.code()).isEqualTo(DashboardService.PUBLICATION_REJECTED);
                    assertThat(e.params()).containsEntry("dataset", "fixo.solto");
                });
    }

    // Cenário: Chave da plataforma usada pelo tenant.
    @Test
    void chaveDaPlataformaNaoPodeSerCriadaNoTenant() {
        catalogo.savePlatform(plataforma, json("{\"key\": \"ibge.ufs\", \"name\": \"UFs\", \"type\": \"static\","
                + " \"scope\": {\"tenant\": \"global\"}, \"definition\": {\"rows\": [{\"uf\": \"PR\"}]}}"));

        assertThatThrownBy(() -> estatico("ibge.ufs", 1, "required"))
                .isInstanceOfSatisfying(DatasetCatalogException.class,
                        e -> assertThat(e.code()).isEqualTo(DatasetCatalogException.KEY_TAKEN));
        assertThat(catalogo.resolve("tenant-b", "ibge.ufs")).hasValueSatisfying(e -> {
            assertThat(e.origin()).isEqualTo(DatasetOrigin.PLATFORM);
            assertThat(e.definition().scope().tenant()).isEqualTo(TenantRule.GLOBAL);
        });
    }

    // Cenário: Gravação por quem não é da plataforma.
    @Test
    void datasetDaPlataformaSoPorPlatformAdmin() {
        Scope adminTenant = escopo("tenant-a", "dora", Map.of(), Roles.DASH_ADMIN, Roles.DATASET_ADMIN);

        assertThatThrownBy(() -> catalogo.savePlatform(adminTenant, json("{\"key\": \"x\", \"name\": \"x\","
                + " \"type\": \"static\", \"scope\": {\"tenant\": \"global\"}, \"definition\": {\"rows\": []}}")))
                .isInstanceOf(PermissionDeniedException.class);
    }

    // Cenários (configuration): Padrão da plataforma, Plataforma cria no tenant, Liberado ao tenant.
    @Test
    void quemCriaDatasetsSegueDatasetsAuthoring() {
        Scope datasetAdmin = escopo("tenant-a", "dora", Map.of(), Roles.DATASET_ADMIN);
        String doc = "{\"key\": \"fixo.x\", \"name\": \"x\", \"type\": \"static\", \"scope\": {\"tenant\": \"required\"},"
                + " \"definition\": {\"rows\": []}}";

        assertThatThrownBy(() -> catalogo.save(datasetAdmin, json(doc))).as("padrão platform")
                .isInstanceOf(PermissionDeniedException.class);
        assertThat(catalogo.save(plataforma, json(doc)).key()).as("PLATFORM_ADMIN cria no tenant").isEqualTo("fixo.x");

        parametros.save("tenant-a", "datasets.authoring", "\"tenant-admin\"", "admin", Instant.EPOCH);
        parametros.save("tenant-a", "datasets.allowed-types", "[\"sql\"]", "admin", Instant.EPOCH);
        assertThatThrownBy(() -> catalogo.save(datasetAdmin, json(doc))).as("static fora de allowed-types")
                .isInstanceOfSatisfying(DatasetCatalogException.class,
                        e -> assertThat(e.code()).isEqualTo(DatasetCatalogException.TYPE_NOT_ALLOWED));
        parametros.save("tenant-a", "datasets.allowed-types", "[\"sql\", \"static\"]", "admin", Instant.EPOCH);
        assertThat(catalogo.save(datasetAdmin, json(doc)).key()).isEqualTo("fixo.x");
    }

    @Test
    void escopoPorAtributoSemAtributoESemBypassResponde403() {
        assertThatThrownBy(() -> DataService.bindScope(escopo("t", "u", Map.of()),
                new ScopeRule(TenantRule.REQUIRED, true, "vendedorId", Set.of("GESTOR"))))
                .isInstanceOfSatisfying(DataQueryException.class,
                        e -> assertThat(e.code()).isEqualTo(DataQueryException.SCOPE_ATTRIBUTE_MISSING));
        var bypass = DataService.bindScope(escopo("t", "u", Map.of(), "GESTOR"),
                new ScopeRule(TenantRule.REQUIRED, true, "vendedorId", Set.of("GESTOR")));
        assertThat(bypass.bypassed()).isTrue();
        assertThat(bypass.attributeValue()).isNull();
    }

    // Link de exibição (ADR-024; spec data-access, "Dados pelo link de exibição") -------------------

    private tech.integrall.archboard.core.painel.exibicao.DisplayLinkService links() {
        return new tech.integrall.archboard.core.painel.exibicao.DisplayLinkService(
                new tech.integrall.archboard.core.painel.exibicao.InMemoryDisplayLinkStore(), loja, permissoes, configuracao, auditoria, relogio);
    }

    // Cenário: Escopo fixo do link.
    @Test
    void linkDeExibicaoUsaOEscopoFixoEAPublicacaoDele() {
        DashboardDraft d = paineis.create(publicador, painel("metas.vendedor"));
        var r = paineis.publish(publicador, d.id(), List.of());
        var servico = links();
        var criado = servico.create(publicador, d.id(), r.id(), "TV", Map.of("vendedorId", 42), 30);
        var sessao = servico.authenticate(criado.token());

        DataResponse resposta = dados.queryForDisplay(sessao.scope(), r.id(), servico.release(sessao).documentJson(),
                new DataRequest(null, null, "w1", "metas.vendedor", null));

        assertThat(resposta.rows()).hasSize(1);
        assertThat(ultimoEscopo.userId()).isEqualTo("display:" + criado.link().id());
        assertThat(ultimoEscopo.roles()).isEmpty();
        assertThat(ultimoEscopo.attributes()).isEqualTo(Map.of("vendedorId", 42));
        // Auditoria da chamada pelo usuário sintético.
        assertThat(auditoria.events().stream().filter(e -> "data.query".equals(e.type()) || e.type().startsWith("data"))
                .map(e -> e.userId())).contains("display:" + criado.link().id());
    }

    // Cenário: Outra publicação pelo mesmo token.
    @Test
    void linkDeExibicaoRecusaOutraPublicacaoERascunho() {
        DashboardDraft d = paineis.create(publicador, painel("metas.vendedor"));
        var r = paineis.publish(publicador, d.id(), List.of());
        var servico = links();
        var sessao = servico.authenticate(servico.create(publicador, d.id(), r.id(), "TV", Map.of(), 30).token());
        String doc = servico.release(sessao).documentJson();
        int antes = execucoesDoProvider.get();

        assertThatThrownBy(() -> dados.queryForDisplay(sessao.scope(), r.id(), doc, new DataRequest("outra", null, "w1", "metas.vendedor", null)))
                .hasFieldOrPropertyWithValue("code", "display.link.other-release");
        assertThatThrownBy(() -> dados.queryForDisplay(sessao.scope(), r.id(), doc, new DataRequest(null, d.id(), "w1", "metas.vendedor", null)))
                .hasFieldOrPropertyWithValue("code", "display.link.other-release");
        // Widget que não está na publicação: recusado sem executar o dataset.
        assertThatThrownBy(() -> dados.queryForDisplay(sessao.scope(), r.id(), doc, new DataRequest(null, null, "w9", "metas.vendedor", null)))
                .hasFieldOrPropertyWithValue("code", DataQueryException.WIDGET_NOT_FOUND);
        assertThat(execucoesDoProvider.get()).isEqualTo(antes);
    }
}
