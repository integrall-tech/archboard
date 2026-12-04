package tech.integrall.archboard.core.templates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.auditoria.AuditEventTypes;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.InMemoryDatasetStore;
import tech.integrall.archboard.core.dados.catalogo.DatasetService;
import tech.integrall.archboard.core.dados.definicao.OutputField;
import tech.integrall.archboard.core.dados.definicao.ScopeRule;
import tech.integrall.archboard.core.dados.execucao.DatasetContract;
import tech.integrall.archboard.core.dados.execucao.DatasetProvider;
import tech.integrall.archboard.core.dados.execucao.DatasetQuery;
import tech.integrall.archboard.core.dados.execucao.DatasetResult;
import tech.integrall.archboard.core.dados.execucao.FieldInfo;
import tech.integrall.archboard.core.erro.NotFoundException;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.armazenamento.InMemoryDashboardStore;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.permissao.Roles;
import tools.jackson.databind.json.JsonMapper;

/** Templates (RFC-004, seção 4; spec packaging, "Templates independentes de tenant"). */
class TemplateServiceTest {

    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13};

    final Clock relogio = Clock.fixed(Instant.parse("2026-12-04T12:00:00Z"), ZoneOffset.UTC);
    final RecordingAuditSink auditoria = new RecordingAuditSink();
    final RolePermissionEvaluator permissoes = new RolePermissionEvaluator();
    final InMemoryTenantSettingStore parametros = new InMemoryTenantSettingStore();
    final InstallationSettings instalacao = InstallationSettings.from(Map.of("settings.cache-ttl", "0s"));
    final TenantSettings cfg = new TenantSettings(new DefaultSettingsProvider(parametros, instalacao, relogio), instalacao, permissoes,
            auditoria, relogio, List.of());

    final DatasetProvider metas = new DatasetProvider() {
        @Override
        public String key() {
            return "metas.supervisor";
        }

        @Override
        public DatasetContract contract() {
            return new DatasetContract("Metas", List.of(), List.of(new OutputField("meta", "number", "measure", "BRL", null)),
                    ScopeRule.tenantOnly());
        }

        @Override
        public DatasetResult execute(DatasetQuery query, Scope scope) {
            return new DatasetResult(List.of(new FieldInfo("meta", "number", "BRL")), List.of(Map.of("meta", 1)), false);
        }
    };

    final DatasetService catalogo = new DatasetService(new InMemoryDatasetStore(), List.of(metas), (t, k) -> Optional.empty(),
            permissoes, cfg, auditoria, relogio);
    final DashboardService paineis = new DashboardService(new InMemoryDashboardStore(), permissoes, auditoria, new DashboardFormat(),
            cfg, relogio, List.of(catalogo));
    final InMemoryTemplateStore loja = new InMemoryTemplateStore();

    static final String PAINEL = "{\"schemaVersion\": 1, \"name\": \"Visão do gestor\","
            + " \"layout\": {\"mode\": \"grid\", \"columns\": 24, \"rowHeight\": 16, \"gap\": 8, \"breakpoints\": {}},"
            + " \"widgets\": ["
            + "{\"id\": \"w1\", \"type\": \"kpi-card\", \"typeVersion\": 1, \"placement\": {\"lg\": {\"x\": 0, \"y\": 0, \"w\": 6, \"h\": 3}},"
            + " \"data\": {\"dataset\": \"metas.supervisor\"}},"
            + "{\"id\": \"w2\", \"type\": \"kpi-card\", \"typeVersion\": 1, \"placement\": {\"lg\": {\"x\": 6, \"y\": 0, \"w\": 6, \"h\": 3}},"
            + " \"data\": {\"dataset\": \"clientes.cobertura\"}}]}";

    final DashboardTemplate doProduto = TemplateFiles.parse("gestor.json", "{\"format\": \"archboard-template\", \"formatVersion\": 1,"
            + " \"id\": \"gestor-comercial\", \"name\": \"Visão do gestor comercial\", \"category\": \"Vendas\", \"dashboard\": "
            + PAINEL.replace("{\"schemaVersion\"", "{\"id\": \"descartado\", \"schemaVersion\"") + "}");

    final TemplateProvider produto = new TemplateProvider() {
        @Override
        public List<DashboardTemplate> templates() {
            return List.of(doProduto);
        }

        @Override
        public Optional<byte[]> thumbnail(String id) {
            return id.equals(doProduto.id()) ? Optional.of(PNG) : Optional.empty();
        }
    };

    final TemplateService servico = new TemplateService(loja, produto, paineis, catalogo, new DashboardFormat(), permissoes, cfg,
            auditoria, relogio);

    final Scope autor = new Scope("t1", "ana", Set.of(Roles.DASH_AUTHOR), Map.of());
    final Scope admin = new Scope("t1", "root", Set.of(Roles.DASH_ADMIN), Map.of());
    final Scope leitor = new Scope("t1", "caio", Set.of(Roles.DASH_VIEWER), Map.of());
    final Scope outroTenant = new Scope("t2", "bia", Set.of(Roles.DASH_AUTHOR), Map.of());

    @Test
    void arquivoDoProdutoTemPrefixoESemIdDoPainel() {
        assertThat(doProduto.id()).isEqualTo("product:gestor-comercial");
        assertThat(doProduto.documentJson()).doesNotContain("descartado");
        for (String ruim : new String[] {"{}", "nao-json", "{\"format\": \"archboard-template\", \"formatVersion\": 2}",
                "{\"format\": \"archboard-template\", \"formatVersion\": 1, \"id\": \"../x\", \"name\": \"x\", \"dashboard\": {}}"}) {
            assertThatThrownBy(() -> TemplateFiles.parse("x.json", ruim)).as(ruim).isInstanceOfSatisfying(TemplateException.class,
                    e -> assertThat(e.code()).isEqualTo(TemplateException.FILE_INVALID));
        }
    }

    // Cenário "Template com dataset ausente": o painel é criado, e o relatório nomeia presentes e ausentes.
    @Test
    void aplicarComDatasetAusenteCriaOPainelEInforma() {
        assertThat(servico.list(autor)).singleElement().satisfies(s -> {
            assertThat(s.source()).isEqualTo("product");
            assertThat(s.mode()).isEqualTo("grid");
            assertThat(s.widgetCount()).isEqualTo(2);
            assertThat(s.missingDatasets()).containsExactly("clientes.cobertura");
            assertThat(s.thumbnail()).isTrue();
        });
        AppliedTemplate a = servico.apply(autor, "product:gestor-comercial", "Meu painel");
        assertThat(a.presentDatasets()).containsExactly("metas.supervisor");
        assertThat(a.missingDatasets()).containsExactly("clientes.cobertura");
        assertThat(a.dashboard().name()).isEqualTo("Meu painel");
        assertThat(a.dashboard().documentJson()).contains("clientes.cobertura");
        assertThat(paineis.list(autor)).hasSize(1);
        assertThat(auditoria.types()).contains(AuditEventTypes.TEMPLATE_APPLIED);
    }

    @Test
    void salvarComoTemplateDoTenantIsoladoEApagarSoAdmin() {
        String painel = paineis.create(autor, PAINEL).id();
        DashboardTemplate t = servico.saveFromDashboard(autor, painel, "  Diretoria semanal ", "Diretoria", PNG);
        assertThat(t.source()).isEqualTo("tenant");
        assertThat(t.name()).isEqualTo("Diretoria semanal");
        assertThat(t.documentJson()).doesNotContain(painel);
        assertThat(servico.thumbnail(autor, t.id())).get().isEqualTo(PNG);
        assertThat(servico.list(autor)).extracting(TemplateSummary::id).containsExactly("product:gestor-comercial", t.id());
        // Outro tenant não vê o template do t1.
        assertThat(servico.list(outroTenant)).extracting(TemplateSummary::id).containsExactly("product:gestor-comercial");
        assertThatThrownBy(() -> servico.apply(outroTenant, t.id(), null)).isInstanceOf(NotFoundException.class);

        assertThatThrownBy(() -> servico.delete(autor, t.id())).isInstanceOf(PermissionDeniedException.class);
        assertThatThrownBy(() -> servico.delete(admin, "product:gestor-comercial")).isInstanceOfSatisfying(TemplateException.class,
                e -> assertThat(e.code()).isEqualTo(TemplateException.READ_ONLY));
        servico.delete(admin, t.id());
        assertThat(servico.list(autor)).hasSize(1);
    }

    @Test
    void miniaturaENomeConferidos() {
        String painel = paineis.create(autor, PAINEL).id();
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"/>".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        assertThatThrownBy(() -> servico.saveFromDashboard(autor, painel, "X", null, svg)).isInstanceOfSatisfying(TemplateException.class,
                e -> assertThat(e.code()).isEqualTo(TemplateException.THUMBNAIL_INVALID));
        assertThatThrownBy(() -> servico.saveFromDashboard(autor, painel, " ", null, null)).isInstanceOfSatisfying(TemplateException.class,
                e -> assertThat(e.code()).isEqualTo(TemplateException.NAME_INVALID));
        assertThat(servico.saveFromDashboard(autor, painel, "Sem miniatura", null, null).id()).isNotBlank();
    }

    @Test
    void produtoDesligadoNoTenantELeitorSemAcesso() {
        cfg.set(admin, "templates.product-enabled", JsonMapper.builder().build().valueToTree(false));
        assertThat(servico.list(autor)).isEmpty();
        assertThatThrownBy(() -> servico.apply(autor, "product:gestor-comercial", null)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> servico.list(leitor)).isInstanceOf(PermissionDeniedException.class);
    }
}
