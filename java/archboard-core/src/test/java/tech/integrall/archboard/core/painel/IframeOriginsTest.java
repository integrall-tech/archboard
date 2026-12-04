package tech.integrall.archboard.core.painel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.SettingException;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.armazenamento.InMemoryDashboardStore;
import tech.integrall.archboard.core.painel.armazenamento.ReleaseTarget;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.permissao.Roles;
import tools.jackson.databind.json.JsonMapper;

/** Widget iframe só com origem permitida (RFC-003, seção 4; add-templates-packages-server, A.3). */
class IframeOriginsTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private final Clock relogio = Clock.fixed(Instant.parse("2026-12-04T12:00:00Z"), ZoneOffset.UTC);
    private final TenantSettings configuracao = new TenantSettings(
            new DefaultSettingsProvider(new InMemoryTenantSettingStore(), InstallationSettings.defaults(), relogio),
            InstallationSettings.defaults(), new RolePermissionEvaluator(), new RecordingAuditSink(), relogio, List.of());
    private final DashboardService servico = new DashboardService(new InMemoryDashboardStore(),
            new RolePermissionEvaluator(), new RecordingAuditSink(), new DashboardFormat(), configuracao, relogio);
    private final Scope admin = new Scope("t1", "root", Set.of(Roles.DASH_ADMIN), Map.of());

    private static String painel(String url) {
        String props = url == null ? "{}" : "{\"url\": \"" + url + "\"}";
        return "{\"schemaVersion\": 1, \"name\": \"Painel\","
                + " \"layout\": {\"mode\": \"grid\", \"columns\": 24, \"rowHeight\": 16, \"gap\": 8, \"breakpoints\": {}},"
                + " \"widgets\": [{\"id\": \"w1\", \"type\": \"iframe\", \"typeVersion\": 1,"
                + " \"placement\": {\"lg\": {\"x\": 0, \"y\": 0, \"w\": 6, \"h\": 3}}, \"props\": " + props + "}]}";
    }

    private void permitir(String... origens) {
        configuracao.set(admin, "widgets.iframe-allowed-origins", MAPPER.valueToTree(List.of(origens)));
    }

    @Test
    void origemNormalizada() {
        assertThat(IframeOrigins.origin("https://Relatorios.Exemplo.com.br:443/painel?x=1")).contains("https://relatorios.exemplo.com.br");
        assertThat(IframeOrigins.origin("https://exemplo.com:8443/a")).contains("https://exemplo.com:8443");
        assertThat(IframeOrigins.origin("http://exemplo.com")).isEmpty();
        assertThat(IframeOrigins.origin("javascript:alert(1)")).isEmpty();
        assertThat(IframeOrigins.origin("https://usuario:senha@exemplo.com")).isEmpty();
        assertThat(IframeOrigins.origin("//exemplo.com")).isEmpty();
        assertThat(IframeOrigins.allowed("https://exemplo.com.evil.com/x", List.of("https://exemplo.com"))).isFalse();
        assertThat(IframeOrigins.allowed("https://exemplo.com:8443/x", List.of("https://exemplo.com"))).isFalse();
    }

    // Spec packaging, cenário "Origem fora da lista": a gravação é recusada.
    @Test
    void origemForaDaListaRecusadaAoSalvarEPermitidaAceita() {
        assertThatThrownBy(() -> servico.create(admin, painel("https://relatorios.exemplo.com/painel")))
                .isInstanceOfSatisfying(DashboardValidationException.class, e -> assertThat(e.violations())
                        .extracting(Violation::path, Violation::code)
                        .containsExactly(org.assertj.core.groups.Tuple.tuple("$.widgets[0].props.url", ViolationCodes.IFRAME_ORIGIN)));
        assertThatThrownBy(() -> servico.create(admin, painel("http://relatorios.exemplo.com/painel")))
                .isInstanceOf(DashboardValidationException.class);
        permitir("https://relatorios.exemplo.com");
        assertThat(servico.create(admin, painel("https://relatorios.exemplo.com/painel")).id()).isNotBlank();
        assertThatThrownBy(() -> servico.create(admin, painel("https://outro.exemplo.com/")))
                .isInstanceOf(DashboardValidationException.class);
        // Sem url, o widget fica vazio: não é violação.
        assertThat(servico.create(admin, painel(null)).id()).isNotBlank();
    }

    // Origem tirada da lista depois: o painel antigo não publica.
    @Test
    void publicacaoConfereDeNovo() {
        permitir("https://relatorios.exemplo.com");
        String id = servico.create(admin, painel("https://relatorios.exemplo.com/painel")).id();
        permitir();
        assertThatThrownBy(() -> servico.publish(admin, id, List.of(new ReleaseTarget("home", null, null))))
                .isInstanceOf(DashboardValidationException.class);
    }

    @Test
    void parametroSoAceitaOrigens() {
        for (String ruim : new String[] {"http://exemplo.com", "https://exemplo.com/caminho", "exemplo.com", "*"}) {
            assertThatThrownBy(() -> permitir(ruim)).as(ruim).isInstanceOfSatisfying(SettingException.class,
                    e -> assertThat(e.code()).isEqualTo(SettingException.INVALID_VALUE));
        }
        permitir("https://exemplo.com", "https://bi.exemplo.com:8443", "https://exemplo.com/");
        assertThat(configuracao.effectiveForViewer(new Scope("t1", "caio", Set.of(Roles.DASH_VIEWER), Map.of())))
                .containsKey("widgets.iframe-allowed-origins");
    }
}
