package tech.integrall.archboard.core.painel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.auditoria.AuditEventTypes;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.erro.NotFoundException;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;
import tech.integrall.archboard.core.painel.armazenamento.DashboardRelease;
import tech.integrall.archboard.core.painel.armazenamento.InMemoryDashboardStore;
import tech.integrall.archboard.core.painel.armazenamento.ReleaseTarget;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.permissao.Roles;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Spec dashboard-model, pelo serviço do núcleo. */
class DashboardServiceTest {

    private static final Instant AGORA = Instant.parse("2026-11-29T12:00:00Z");
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final RecordingAuditSink auditoria = new RecordingAuditSink();
    private final Clock relogio = Clock.fixed(AGORA, ZoneOffset.UTC);
    private final InMemoryTenantSettingStore parametros = new InMemoryTenantSettingStore();
    private final TenantSettings configuracao = new TenantSettings(
            new DefaultSettingsProvider(parametros, InstallationSettings.defaults(), relogio),
            InstallationSettings.defaults(), new RolePermissionEvaluator(), new RecordingAuditSink(), relogio, List.of());
    private final DashboardService servico = new DashboardService(new InMemoryDashboardStore(),
            new RolePermissionEvaluator(), auditoria, new DashboardFormat(), configuracao, relogio);

    private final Scope publicadorA = escopo("tenant-a", "ana", Roles.DASH_PUBLISHER);
    private final Scope autorB = escopo("tenant-b", "bruno", Roles.DASH_AUTHOR);

    private static Scope escopo(String tenant, String usuario, String... papeis) {
        return new Scope(tenant, usuario, Set.of(papeis), Map.of());
    }

    private static String painelDoPrototipo() throws IOException {
        return Files.readString(Path.of("../../schema/exemplos/validos/vendas-do-mes.json"));
    }

    // Cenário: Painel válido é gravado — devolve o identificador e a data de alteração.
    @Test
    void painelValidoEGravadoComIdentificadorEDataDeAlteracao() throws IOException {
        DashboardDraft d = servico.create(publicadorA, painelDoPrototipo());

        assertThat(d.id()).isNotBlank();
        assertThat(d.updatedAt()).isEqualTo(AGORA);
        assertThat(servico.document(publicadorA, d.id()).getId()).as("id do documento é o do painel").isEqualTo(d.id());
        assertThat(auditoria.types()).containsExactly(AuditEventTypes.DASHBOARD_CREATED);
    }

    // Cenário: Painel inválido é recusado — nada é gravado.
    @Test
    void painelInvalidoNaoEGravado() throws IOException {
        ObjectNode doc = (ObjectNode) MAPPER.readTree(painelDoPrototipo());
        ((ObjectNode) doc.get("widgets").get(2)).remove("type");

        assertThatThrownBy(() -> servico.create(publicadorA, doc.toString()))
                .isInstanceOfSatisfying(DashboardValidationException.class, e -> assertThat(e.violations())
                        .extracting(Violation::path, Violation::code)
                        .containsExactly(tuple("$.widgets[2].type", ViolationCodes.REQUIRED)));
        assertThat(servico.list(publicadorA)).isEmpty();
        assertThat(auditoria.events()).isEmpty();
    }

    // Cenário: Edição não altera o que está publicado.
    @Test
    void edicaoNaoAlteraAPublicacaoAtiva() throws IOException {
        DashboardDraft d = servico.create(publicadorA, painelDoPrototipo());
        DashboardRelease publicada = servico.publish(publicadorA, d.id(), List.of(new ReleaseTarget("home", null, null)));

        ObjectNode alterado = (ObjectNode) MAPPER.readTree(servico.get(publicadorA, d.id()).documentJson());
        alterado.put("name", "Vendas do mês, rascunho novo");
        servico.saveDraft(publicadorA, d.id(), alterado.toString());

        DashboardRelease lida = servico.release(publicadorA, publicada.id());
        assertThat(MAPPER.readTree(lida.documentJson()).get("name").asString()).isEqualTo("Vendas do mês");
        assertThat(servico.get(publicadorA, d.id()).name()).isEqualTo("Vendas do mês, rascunho novo");
        assertThat(servico.get(publicadorA, d.id()).activeReleaseId()).isEqualTo(publicada.id());
    }

    @Test
    void publicacaoCopiaOsDatasetsUsados() throws IOException {
        DashboardDraft d = servico.create(publicadorA, painelDoPrototipo());

        DashboardRelease r = servico.publish(publicadorA, d.id(), List.of());

        assertThat(r.datasets()).containsExactly("metas.supervisor", "vendas.por-dia", "vendas.por-familia",
                "vendas.por-vendedor", "vendas.total");
        assertThat(r.number()).isEqualTo(1);
    }

    // Cenário: Painel de outro tenant não é encontrado.
    @Test
    void painelDeOutroTenantResponde404() throws IOException {
        DashboardDraft doA = servico.create(publicadorA, painelDoPrototipo());
        DashboardRelease publicada = servico.publish(publicadorA, doA.id(), List.of(new ReleaseTarget(null, null, null)));
        Scope visualizadorB = escopo("tenant-b", "bia", Roles.DASH_VIEWER);

        assertThatThrownBy(() -> servico.get(autorB, doA.id())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> servico.saveDraft(autorB, doA.id(), painelDoPrototipo())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> servico.delete(autorB, doA.id())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> servico.versions(autorB, doA.id())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> servico.release(visualizadorB, publicada.id())).isInstanceOf(NotFoundException.class);
        assertThat(servico.list(autorB)).isEmpty();
        assertThat(servico.releaseInSlot(visualizadorB, null)).isEmpty();
    }

    @Test
    void semPermissaoERecusadoAntesDeTocarNoArmazenamento() throws IOException {
        Scope visualizador = escopo("tenant-a", "vera", Roles.DASH_VIEWER);
        DashboardDraft d = servico.create(publicadorA, painelDoPrototipo());
        Scope autorA = escopo("tenant-a", "abel", Roles.DASH_AUTHOR);

        assertThatThrownBy(() -> servico.create(visualizador, painelDoPrototipo())).isInstanceOf(PermissionDeniedException.class);
        assertThatThrownBy(() -> servico.get(visualizador, d.id())).isInstanceOf(PermissionDeniedException.class);
        assertThatThrownBy(() -> servico.publish(autorA, d.id(), List.of())).isInstanceOf(PermissionDeniedException.class);
    }

    @Test
    void visualizadorSoLePublicacaoAtivaQueOAlcanca() throws IOException {
        DashboardDraft d = servico.create(publicadorA, painelDoPrototipo());
        DashboardRelease r1 = servico.publish(publicadorA, d.id(), List.of(new ReleaseTarget("home", "VENDEDOR", null)));
        Scope vendedor = escopo("tenant-a", "vitor", Roles.DASH_VIEWER, "VENDEDOR");
        Scope gestor = escopo("tenant-a", "gil", Roles.DASH_VIEWER, "GESTOR");

        assertThat(servico.release(vendedor, r1.id()).id()).isEqualTo(r1.id());
        assertThat(servico.releaseInSlot(vendedor, "home")).hasValueSatisfying(r -> assertThat(r.id()).isEqualTo(r1.id()));
        assertThatThrownBy(() -> servico.release(gestor, r1.id())).isInstanceOf(NotFoundException.class);

        DashboardRelease r2 = servico.publish(publicadorA, d.id(), List.of(new ReleaseTarget("home", "GESTOR", null)));
        assertThatThrownBy(() -> servico.release(vendedor, r1.id())).as("r1 não está mais ativa").isInstanceOf(NotFoundException.class);
        assertThat(servico.release(gestor, r2.id()).id()).isEqualTo(r2.id());
    }

    @Test
    void reverterReativaPublicacaoAnteriorERegistraQuem() throws IOException {
        DashboardDraft d = servico.create(publicadorA, painelDoPrototipo());
        DashboardRelease r1 = servico.publish(publicadorA, d.id(), List.of());
        servico.publish(publicadorA, d.id(), List.of());

        DashboardDraft revertido = servico.revert(publicadorA, d.id(), r1.id());

        assertThat(revertido.activeReleaseId()).isEqualTo(r1.id());
        assertThat(auditoria.events()).last().satisfies(e -> {
            assertThat(e.type()).isEqualTo(AuditEventTypes.RELEASE_REVERTED);
            assertThat(e.userId()).isEqualTo("ana");
            assertThat(e.resourceId()).isEqualTo(r1.id());
        });
    }

    @Test
    void restaurarVersaoTrazODocumentoDeVoltaSemApagarOHistorico() throws IOException {
        DashboardDraft d = servico.create(publicadorA, painelDoPrototipo());
        servico.createVersion(publicadorA, d.id(), "antes da mudança");
        ObjectNode alterado = (ObjectNode) MAPPER.readTree(servico.get(publicadorA, d.id()).documentJson());
        alterado.put("name", "Outro nome");
        servico.saveDraft(publicadorA, d.id(), alterado.toString());

        servico.restoreVersion(publicadorA, d.id(), 1);

        assertThat(servico.get(publicadorA, d.id()).name()).isEqualTo("Vendas do mês");
        assertThat(servico.versions(publicadorA, d.id())).hasSize(1);
        assertThat(auditoria.types()).contains(AuditEventTypes.DASHBOARD_VERSION_RESTORED);
    }

    @Test
    void duplicarCriaPainelNovoComONomeDado() throws IOException {
        DashboardDraft d = servico.create(publicadorA, painelDoPrototipo());

        DashboardDraft copia = servico.duplicate(publicadorA, d.id(), "Vendas do mês, filial Londrina");

        assertThat(copia.id()).isNotEqualTo(d.id());
        assertThat(copia.name()).isEqualTo("Vendas do mês, filial Londrina");
        assertThat(servico.document(publicadorA, copia.id()).getWidgets()).hasSize(9);
    }

    // Cenário (configuration): Intervalo de painel abaixo do mínimo.
    @Test
    void intervaloDeAtualizacaoAbaixoDoMinimoDoTenantERecusado() throws IOException {
        ObjectNode doc = (ObjectNode) MAPPER.readTree(painelDoPrototipo());
        ((ObjectNode) doc.get("refresh")).put("intervalSeconds", 10);

        assertThatThrownBy(() -> servico.create(publicadorA, doc.toString()))
                .isInstanceOfSatisfying(DashboardValidationException.class, e -> assertThat(e.violations())
                        .singleElement().satisfies(v -> {
                            assertThat(v.path()).isEqualTo("$.refresh.intervalSeconds");
                            assertThat(v.params()).containsEntry("limit", 30L).containsEntry("setting", "data.min-refresh");
                        }));
    }

    @Test
    void modoDeLayoutDesligadoNoTenantERecusado() throws IOException {
        parametros.save("tenant-a", "layout.modes-enabled", "[\"canvas\"]", "admin", AGORA);

        assertThatThrownBy(() -> servico.create(publicadorA, painelDoPrototipo()))
                .isInstanceOfSatisfying(DashboardValidationException.class, e -> assertThat(e.violations())
                        .extracting(Violation::path).containsExactly("$.layout.mode"));
    }

    // RFC-005, regra 3: reduzir o limite não altera o painel; a publicação aponta o que excede.
    @Test
    void limiteReduzidoDepoisDaGravacaoBarraAPublicacao() throws IOException {
        InstallationSettings semCache = InstallationSettings.from(Map.of("settings.cache-ttl", "0s"));
        TenantSettings cfg = new TenantSettings(new DefaultSettingsProvider(parametros, semCache, relogio), semCache,
                new RolePermissionEvaluator(), new RecordingAuditSink(), relogio, List.of());
        DashboardService svc = new DashboardService(new InMemoryDashboardStore(), new RolePermissionEvaluator(),
                auditoria, new DashboardFormat(), cfg, relogio);
        DashboardDraft d = svc.create(publicadorA, painelDoPrototipo());

        parametros.saveBehindTheCache("tenant-a", "data.min-refresh", "\"10m\"");

        assertThat(svc.get(publicadorA, d.id()).name()).as("o painel gravado continua").isEqualTo("Vendas do mês");
        assertThatThrownBy(() -> svc.publish(publicadorA, d.id(), List.of()))
                .isInstanceOfSatisfying(DashboardValidationException.class, e -> assertThat(e.violations())
                        .extracting(Violation::path).containsExactly("$.refresh.intervalSeconds"));
    }

    // add-blueprint, 2.2 e 2.3: o blueprint é validado ao salvar; os nós órfãos, só na publicação.
    @Test
    void blueprintValidadoAoSalvarEOrfaoBloqueiaAPublicacao() throws java.io.IOException {
        tools.jackson.databind.json.JsonMapper json = tools.jackson.databind.json.JsonMapper.builder().build();
        tools.jackson.databind.node.ObjectNode doc = (tools.jackson.databind.node.ObjectNode) json.readTree(
                java.nio.file.Files.readString(java.nio.file.Path.of("../../schema/exemplos/validos/blueprint-completo.json")));
        parametros.save("tenant-a", "blueprint.navigate-routes", "[\"clientes.detalhe\"]", "root", AGORA);
        // Expressão que tenta o navegador: recusada ao salvar.
        ((tools.jackson.databind.node.ObjectNode) doc.path("blueprint").path("nodes").get(1)).put("expr", "document.cookie");
        assertThatThrownBy(() -> servico.create(publicadorA, doc.toString()))
                .isInstanceOfSatisfying(DashboardValidationException.class, e -> assertThat(e.violations())
                        .extracting(Violation::code).containsExactly("blueprint.expression.invalid"));
        // Válido, mas com o widget do nó n1 removido: salva, e a publicação é recusada.
        ((tools.jackson.databind.node.ObjectNode) doc.path("blueprint").path("nodes").get(1)).put("expr", "valor.total > 100000");
        tools.jackson.databind.node.ArrayNode widgets = (tools.jackson.databind.node.ArrayNode) doc.path("widgets");
        for (int i = widgets.size() - 1; i >= 0; i--) {
            if (widgets.get(i).path("id").asString().equals("w7")) {
                widgets.remove(i);
            }
        }
        var rascunho = servico.create(publicadorA, doc.toString());
        assertThatThrownBy(() -> servico.publish(publicadorA, rascunho.id(), java.util.List.of()))
                .isInstanceOfSatisfying(DashboardValidationException.class, e -> assertThat(e.violations())
                        .extracting(Violation::code).containsExactly("blueprint.node.orphan"));
    }
}
