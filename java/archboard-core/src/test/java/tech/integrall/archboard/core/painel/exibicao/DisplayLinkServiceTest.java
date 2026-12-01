package tech.integrall.archboard.core.painel.exibicao;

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
import tech.integrall.archboard.core.painel.DashboardFormat;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;
import tech.integrall.archboard.core.painel.armazenamento.DashboardRelease;
import tech.integrall.archboard.core.painel.armazenamento.InMemoryDashboardStore;
import tech.integrall.archboard.core.painel.armazenamento.ReleaseTarget;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.permissao.Roles;

/** ADR-024 pelo núcleo: token, escopo fixo, validade, revogação e auditoria do link de exibição. */
class DisplayLinkServiceTest {

    /** Relógio ajustável: a validade passa sem esperar. */
    private static final class Relogio extends Clock {
        Instant agora = Instant.parse("2026-12-01T12:00:00Z");

        @Override
        public Instant instant() {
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
    private final RecordingAuditSink auditoria = new RecordingAuditSink();
    private final InMemoryTenantSettingStore parametros = new InMemoryTenantSettingStore();
    // Sem cache de parâmetros: o teto de validade gravado no teste vale na hora.
    private final InstallationSettings instalacao = InstallationSettings.from(Map.of("settings.cache-ttl", "0s"));
    private final TenantSettings configuracao = new TenantSettings(
            new DefaultSettingsProvider(parametros, instalacao, relogio),
            instalacao, new RolePermissionEvaluator(), auditoria, relogio, List.of());
    private final InMemoryDashboardStore loja = new InMemoryDashboardStore();
    private final DashboardService paineis = new DashboardService(loja, new RolePermissionEvaluator(), auditoria,
            new DashboardFormat(), configuracao, relogio);
    private final InMemoryDisplayLinkStore links = new InMemoryDisplayLinkStore();
    private final DisplayLinkService servico = new DisplayLinkService(links, loja, new RolePermissionEvaluator(), configuracao,
            auditoria, relogio);

    private final Scope publicador = new Scope("tenant-a", "paulo", Set.of(Roles.DASH_PUBLISHER), Map.of());
    private final Scope leitor = new Scope("tenant-a", "vera", Set.of(Roles.DASH_VIEWER), Map.of());
    private final Scope outroTenant = new Scope("tenant-b", "bia", Set.of(Roles.DASH_PUBLISHER), Map.of());

    private DashboardRelease publicado() throws IOException {
        DashboardDraft d = paineis.create(publicador, Files.readString(Path.of("../../schema/exemplos/validos/vendas-do-mes.json")));
        return paineis.publish(publicador, d.id(), List.of(new ReleaseTarget("home.gestor", null, null)));
    }

    @Test
    void tokenApareceUmaVezEOBancoGuardaSoOHash() throws IOException {
        DashboardRelease r = publicado();
        CreatedDisplayLink criado = servico.create(publicador, r.dashboardId(), r.id(), "TV da sala", Map.of("vendedorId", 42), 30);

        // 256 bits em base64url, sem preenchimento.
        assertThat(criado.token()).hasSize(43).matches("[A-Za-z0-9_-]+");
        DisplayLink gravado = links.all().get(0);
        assertThat(gravado.tokenHash()).hasSize(64).isNotEqualTo(criado.token()).doesNotContain(criado.token());
        assertThat(gravado.expiresAt()).isEqualTo(relogio.agora.plusSeconds(30L * 86400));
        // Auditoria sem o token.
        var evento = auditoria.events().stream().filter(e -> e.type().equals(AuditEventTypes.DISPLAY_LINK_CREATED)).findFirst().orElseThrow();
        assertThat(evento.details().toString()).doesNotContain(criado.token()).doesNotContain(gravado.tokenHash());
        // Lista sem token.
        assertThat(servico.list(publicador, r.dashboardId(), r.id())).extracting(DisplayLink::name).containsExactly("TV da sala");
    }

    // Cenário: Escopo fixo do link — o escopo da sessão é o do link, sem papéis, com usuário sintético.
    @Test
    void autenticarDaOEscopoFixoDoLink() throws IOException {
        DashboardRelease r = publicado();
        CreatedDisplayLink criado = servico.create(publicador, r.dashboardId(), r.id(), "TV", Map.of("vendedorId", 42), 7);
        DisplaySession sessao = servico.authenticate(criado.token());
        assertThat(sessao.scope().tenantId()).isEqualTo("tenant-a");
        assertThat(sessao.scope().userId()).isEqualTo("display:" + criado.link().id());
        assertThat(sessao.scope().roles()).isEmpty();
        assertThat(sessao.scope().attributes()).isEqualTo(Map.of("vendedorId", 42));
        assertThat(servico.release(sessao).id()).isEqualTo(r.id());
        // Primeiro uso do dia auditado uma vez.
        servico.authenticate(criado.token());
        assertThat(auditoria.events().stream().filter(e -> e.type().equals(AuditEventTypes.DISPLAY_LINK_USED))).hasSize(1);
    }

    // Cenários: Token revogado; Link vencido.
    @Test
    void revogadoEVencidoSaoRecusados() throws IOException {
        DashboardRelease r = publicado();
        CreatedDisplayLink a = servico.create(publicador, r.dashboardId(), r.id(), "A", Map.of(), 1);
        CreatedDisplayLink b = servico.create(publicador, r.dashboardId(), r.id(), "B", Map.of(), 1);
        servico.revoke(publicador, r.dashboardId(), r.id(), a.link().id());
        assertThatThrownBy(() -> servico.authenticate(a.token())).hasFieldOrPropertyWithValue("code", DisplayLinkException.REVOKED);
        relogio.agora = relogio.agora.plusSeconds(86400);
        assertThatThrownBy(() -> servico.authenticate(b.token())).hasFieldOrPropertyWithValue("code", DisplayLinkException.EXPIRED);
        assertThatThrownBy(() -> servico.authenticate("nao-existe")).hasFieldOrPropertyWithValue("code", DisplayLinkException.INVALID);
        assertThatThrownBy(() -> servico.authenticate(null)).hasFieldOrPropertyWithValue("code", DisplayLinkException.INVALID);
    }

    @Test
    void validadeLimitadaPeloTenantEPermissaoDePublicar() throws IOException {
        DashboardRelease r = publicado();
        parametros.save("tenant-a", "display.token-max-days", "10", "admin", relogio.agora);
        assertThatThrownBy(() -> servico.create(publicador, r.dashboardId(), r.id(), "TV", Map.of(), 11))
                .hasFieldOrPropertyWithValue("code", DisplayLinkException.VALIDITY);
        assertThatThrownBy(() -> servico.create(publicador, r.dashboardId(), r.id(), "TV", Map.of(), 0))
                .hasFieldOrPropertyWithValue("code", DisplayLinkException.VALIDITY);
        assertThatThrownBy(() -> servico.create(leitor, r.dashboardId(), r.id(), "TV", Map.of(), 5))
                .isInstanceOf(PermissionDeniedException.class);
        assertThatThrownBy(() -> servico.create(publicador, r.dashboardId(), r.id(), " ", Map.of(), 5))
                .hasFieldOrPropertyWithValue("code", DisplayLinkException.REQUEST_INVALID);
        assertThatThrownBy(() -> servico.create(publicador, r.dashboardId(), r.id(), "TV", Map.of("x", Map.of("y", 1)), 5))
                .hasFieldOrPropertyWithValue("code", DisplayLinkException.REQUEST_INVALID);
        // Outro tenant não enxerga a publicação.
        assertThatThrownBy(() -> servico.create(outroTenant, r.dashboardId(), r.id(), "TV", Map.of(), 5))
                .isInstanceOf(NotFoundException.class);
    }

    // Hospedeiro sem loja de links: a funcionalidade fica desligada, sem impedir o resto.
    @Test
    void semLojaDeLinksAFuncionalidadeFicaDesligada() throws IOException {
        DashboardRelease r = publicado();
        DisplayLinkService desligado = new DisplayLinkService(DisplayLinkStore.UNAVAILABLE, loja, new RolePermissionEvaluator(),
                configuracao, auditoria, relogio);
        assertThatThrownBy(() -> desligado.create(publicador, r.dashboardId(), r.id(), "TV", Map.of(), 5))
                .hasFieldOrPropertyWithValue("code", DisplayLinkException.UNAVAILABLE);
        assertThat(desligado.list(publicador, r.dashboardId(), r.id())).isEmpty();
        assertThatThrownBy(() -> desligado.authenticate("qualquer")).hasFieldOrPropertyWithValue("code", DisplayLinkException.INVALID);
    }
}
