package tech.integrall.archboard.core.painel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.erro.NotFoundException;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;
import tech.integrall.archboard.core.painel.armazenamento.InMemoryDashboardStore;
import tech.integrall.archboard.core.painel.armazenamento.ReleaseTarget;
import tech.integrall.archboard.core.painel.destino.ReleaseTargetSearch;
import tech.integrall.archboard.core.painel.destino.TargetKind;
import tech.integrall.archboard.core.painel.destino.TargetOption;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.permissao.Roles;

/** ADR-023 pelo núcleo: gravação otimista, lista com modo e destino, parâmetros efetivos e destinos. */
class ApoioAoEditorTest {

    /** Relógio que avança um segundo e meio microssegundo a cada leitura: cada gravação tem revisão nova. */
    private static final class Relogio extends Clock {
        private Instant agora = Instant.parse("2026-11-30T12:00:00.123456789Z");

        @Override
        public Instant instant() {
            agora = agora.plusSeconds(1).plusNanos(500);
            return agora;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private final Relogio relogio = new Relogio();
    private final InMemoryTenantSettingStore parametros = new InMemoryTenantSettingStore();
    private final TenantSettings configuracao = new TenantSettings(
            new DefaultSettingsProvider(parametros, InstallationSettings.defaults(), relogio),
            InstallationSettings.defaults(), new RolePermissionEvaluator(), new RecordingAuditSink(), relogio, List.of());
    private final DashboardService servico = new DashboardService(new InMemoryDashboardStore(),
            new RolePermissionEvaluator(), new RecordingAuditSink(), new DashboardFormat(), configuracao, relogio);

    private final Scope autor = escopo("tenant-a", "ana", Roles.DASH_AUTHOR);
    private final Scope publicador = escopo("tenant-a", "paulo", Roles.DASH_PUBLISHER);
    private final Scope leitor = escopo("tenant-a", "vera", Roles.DASH_VIEWER);

    private static Scope escopo(String tenant, String usuario, String... papeis) {
        return new Scope(tenant, usuario, Set.of(papeis), Map.of());
    }

    private static String painel() throws IOException {
        return Files.readString(Path.of("../../schema/exemplos/validos/vendas-do-mes.json"));
    }

    // Gravação otimista ----------------------------------------------------------------------------

    @Test
    void revisaoEmMicrossegundosMudaACadaGravacao() throws IOException {
        DashboardDraft criado = servico.create(autor, painel());
        assertThat(criado.updatedAt().getNano() % 1000).as("precisão do armazenamento").isZero();

        DashboardDraft salvo = servico.saveDraft(autor, criado.id(), painel(), criado.revision());

        assertThat(salvo.revision()).isNotEqualTo(criado.revision());
        assertThat(servico.get(autor, criado.id()).revision()).isEqualTo(salvo.revision());
    }

    // Cenário: Revisão antiga.
    @Test
    void revisaoAntigaDaConflitoENaoGrava() throws IOException {
        DashboardDraft criado = servico.create(autor, painel());
        DashboardDraft primeiraAba = servico.saveDraft(autor, criado.id(), painel().replace("Vendas do mês", "Primeira aba"),
                criado.revision());

        assertThatThrownBy(() -> servico.saveDraft(autor, criado.id(), painel().replace("Vendas do mês", "Segunda aba"),
                criado.revision()))
                .isInstanceOfSatisfying(DashboardConflictException.class, e -> {
                    assertThat(e.code()).isEqualTo("dashboard.conflict");
                    assertThat(e.params()).containsEntry("id", criado.id());
                });
        assertThat(servico.get(autor, criado.id()).name()).isEqualTo("Primeira aba");
        assertThat(servico.get(autor, criado.id()).revision()).isEqualTo(primeiraAba.revision());
    }

    @Test
    void semRevisaoGravaComoAntes() throws IOException {
        DashboardDraft criado = servico.create(autor, painel());
        servico.saveDraft(autor, criado.id(), painel(), criado.revision());

        DashboardDraft salvo = servico.saveDraft(autor, criado.id(), painel().replace("Vendas do mês", "Sem revisão"));

        assertThat(salvo.name()).isEqualTo("Sem revisão");
    }

    @Test
    void painelInexistenteContinuaDando404ComRevisao() {
        assertThatThrownBy(() -> servico.saveDraft(autor, "nao-existe", painel(), "abc"))
                .isInstanceOf(NotFoundException.class);
    }

    // Lista de painéis -----------------------------------------------------------------------------

    // Cenário: Lista de painéis.
    @Test
    void listaTrazModoDeLayoutEDestinosDaPublicacaoAtiva() throws IOException {
        DashboardDraft publicado = servico.create(publicador, painel());
        servico.publish(publicador, publicado.id(), List.of(new ReleaseTarget("home.antigo", "supervisor", null)));
        servico.publish(publicador, publicado.id(), List.of(new ReleaseTarget("home.supervisor", "supervisor", null)));
        DashboardDraft rascunho = servico.create(publicador, painel().replace("Vendas do mês", "Rascunho"));

        var itens = servico.listing(publicador);

        // Número e destinos da publicação ativa (a segunda); rascunho sem número nem destino.
        assertThat(itens).extracting(i -> i.draft().id(), DashboardListing::layoutMode, DashboardListing::activeReleaseNumber,
                        DashboardListing::targets)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(publicado.id(), "grid", 2, List.of(new ReleaseTarget("home.supervisor", "supervisor", null))),
                        org.assertj.core.groups.Tuple.tuple(rascunho.id(), "grid", null, List.of()));
    }

    // Parâmetros efetivos ---------------------------------------------------------------------------

    // Cenário: Autor sem administração.
    @Test
    void autorLeOsParametrosDoEditorMasNaoOCatalogo() {
        parametros.save("tenant-a", "editor.undo-steps", "150", "admin", Instant.parse("2026-11-30T10:00:00Z"));

        var efetivos = configuracao.effectiveForEditor(autor);

        assertThat(efetivos).containsKeys("editor.undo-steps", "editor.autosave", "layout.grid.columns", "widgets.enabled-types",
                "theme.default-scheme", "data.min-refresh", "export.image.enabled", "publish.self-publish",
                "blueprint.enabled", "assistant.enabled");
        assertThat(efetivos).doesNotContainKeys("assistant.model", "data.max-rows", "blueprint.max-steps");
        assertThat(efetivos.get("editor.undo-steps").asInt()).isEqualTo(150);
        assertThat(efetivos.get("export.image.enabled").isBoolean()).isTrue();
        assertThat(efetivos.get("widgets.enabled-types").isArray()).isTrue();
        assertThatThrownBy(() -> configuracao.describe(autor)).isInstanceOf(PermissionDeniedException.class);
    }

    @Test
    void leitorNaoLeOsParametrosDoEditor() {
        assertThatThrownBy(() -> configuracao.effectiveForEditor(leitor)).isInstanceOf(PermissionDeniedException.class);
    }

    // Cenário: Usuário só com visualização (ADR-023, adendo).
    @Test
    void leitorLeOsParametrosDoVisualizador() {
        parametros.save("tenant-a", "export.image.enabled", "false", "admin", Instant.parse("2026-11-30T10:00:00Z"));

        var efetivos = configuracao.effectiveForViewer(leitor);

        // Blueprint pelo adendo de 03/12/2026: ligado, passos por disparo e limites das expressões.
        assertThat(efetivos).containsOnlyKeys("export.image.enabled", "mobile.offline-cache", "mobile.unsupported-widget", "blueprint.enabled",
                "blueprint.max-steps", "blueprint.max-expression-depth", "blueprint.max-expression-ops", "blueprint.max-list-size",
                "widgets.iframe-allowed-origins");
        assertThat(configuracao.effectiveForDisplay("tenant-a")).isEqualTo(efetivos);
        assertThat(efetivos.get("export.image.enabled").isBoolean()).isTrue();
        assertThat(efetivos.get("export.image.enabled").asBoolean()).isFalse();
        assertThat(efetivos.get("mobile.offline-cache").asBoolean()).isTrue();
        // O app Flutter trata o widget sem versão nativa por este parâmetro (add-flutter-renderer, 3.7).
        assertThat(efetivos.get("mobile.unsupported-widget").asString()).isEqualTo("notice");
        assertThatThrownBy(() -> configuracao.effectiveForEditor(leitor)).isInstanceOf(PermissionDeniedException.class);
    }

    // Destinos -------------------------------------------------------------------------------------

    // Cenário: Busca de papel.
    @Test
    void destinosVemDoDiretorioParaQuemPublica() {
        var busca = new ReleaseTargetSearch(Optional.of((scope, kind, q, limit) ->
                List.of(new TargetOption("supervisor", "Supervisor"), new TargetOption("superintendente", "Superintendente"))
                        .stream().filter(o -> o.value().startsWith(q)).limit(limit).toList()), new RolePermissionEvaluator());

        assertThat(busca.search(publicador, TargetKind.ROLE, " super ", null)).extracting(TargetOption::value)
                .containsExactly("supervisor", "superintendente");
        assertThat(busca.search(publicador, TargetKind.ROLE, "super", 1)).hasSize(1);
        assertThatThrownBy(() -> busca.search(autor, TargetKind.ROLE, "", null)).isInstanceOf(PermissionDeniedException.class);
    }

    @Test
    void semDiretorioARespostaEVazia() {
        var busca = new ReleaseTargetSearch(Optional.empty(), new RolePermissionEvaluator());

        assertThat(busca.search(publicador, TargetKind.SLOT, "", 500)).isEmpty();
    }
}
