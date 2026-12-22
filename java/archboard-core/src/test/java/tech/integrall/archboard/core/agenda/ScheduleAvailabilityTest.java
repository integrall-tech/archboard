package tech.integrall.archboard.core.agenda;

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
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.SettingException;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.permissao.Roles;
import tools.jackson.databind.json.JsonMapper;

/** Tarefa 2.1 (spec scheduled-delivery, "Disponibilidade do envio agendado") e regras dos parâmetros de texto. */
class ScheduleAvailabilityTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final Scope ADMIN = new Scope("t1", "ana", Set.of(Roles.DASH_ADMIN), Map.of());

    private final Clock relogio = Clock.fixed(Instant.parse("2026-12-21T12:00:00Z"), ZoneOffset.UTC);
    private final InMemoryTenantSettingStore armazenamento = new InMemoryTenantSettingStore();

    private final RecipientDirectory diretorio = new RecipientDirectory() {
        @Override
        public List<RecipientGroup> groups(String tenantId) {
            return List.of(new RecipientGroup("rev-a", "Revenda A"));
        }

        @Override
        public List<String> members(String tenantId, String groupId) {
            return List.of();
        }
    };
    private final UserScopeResolver usuarios = (tenantId, userId) -> Optional.empty();
    private final DeliveryChannel canal = new DeliveryChannel() {
        @Override
        public String key() {
            return "email";
        }

        @Override
        public String name() {
            return "E-mail";
        }

        @Override
        public DeliveryResult deliver(Delivery delivery) {
            return DeliveryResult.sent(delivery.recipients().size());
        }
    };
    private final DashboardRenderer desenho = request -> new RenderedFile(new byte[0], "image/png");

    private TenantSettings configuracao(Map<String, String> instalacao) {
        InstallationSettings inst = InstallationSettings.from(instalacao);
        return new TenantSettings(new DefaultSettingsProvider(armazenamento, inst, relogio), inst,
                new RolePermissionEvaluator(), new RecordingAuditSink(), relogio, List.of());
    }

    @Test
    void disponivelSoComOsDoisParametrosEAsQuatroInterfaces() {
        TenantSettings cfg = configuracao(Map.of("schedule.available", "true"));
        ScheduleAvailability completa = new ScheduleAvailability(cfg, diretorio, usuarios, List.of(canal), desenho);
        assertThat(completa.installed()).isTrue();
        // schedule.enabled vem desligado no tenant.
        assertThat(completa.available("t1")).isFalse();
        cfg.set(ADMIN, "schedule.enabled", MAPPER.getNodeFactory().booleanNode(true));
        assertThat(completa.available("t1")).isTrue();
        assertThat(completa.channel("email")).isPresent();
        assertThat(completa.channel("sms")).isEmpty();
    }

    // Cenário: Hospedeiro sem canal.
    @Test
    void semCanalOuSemDesenhoFicaIndisponivel() {
        TenantSettings cfg = configuracao(Map.of("schedule.available", "true", "tenant-defaults.schedule.enabled", "true"));
        assertThat(new ScheduleAvailability(cfg, diretorio, usuarios, List.of(), desenho).available("t1")).isFalse();
        assertThat(new ScheduleAvailability(cfg, diretorio, usuarios, List.of(canal), null).available("t1")).isFalse();
        assertThat(new ScheduleAvailability(cfg, null, usuarios, List.of(canal), desenho).available("t1")).isFalse();
        assertThat(new ScheduleAvailability(cfg, diretorio, null, List.of(canal), desenho).available("t1")).isFalse();
        assertThat(new ScheduleAvailability(cfg, diretorio, usuarios, List.of(canal), desenho).available("t1")).isTrue();
    }

    @Test
    void instalacaoDesligadaVenceOTenant() {
        TenantSettings cfg = configuracao(Map.of("tenant-defaults.schedule.enabled", "true"));
        assertThat(new ScheduleAvailability(cfg, diretorio, usuarios, List.of(canal), desenho).available("t1")).isFalse();
    }

    @Test
    void fusoEEnderecoDeAberturaSaoConferidosAoGravar() {
        TenantSettings cfg = configuracao(Map.of());
        assertThatThrownBy(() -> cfg.set(ADMIN, "schedule.timezone", MAPPER.getNodeFactory().textNode("Brasilia")))
                .isInstanceOfSatisfying(SettingException.class,
                        e -> assertThat(e.code()).isEqualTo(SettingException.INVALID_VALUE));
        cfg.set(ADMIN, "schedule.timezone", MAPPER.getNodeFactory().textNode("America/Manaus"));
        assertThatThrownBy(() -> cfg.set(ADMIN, "schedule.open-url", MAPPER.getNodeFactory().textNode("/paineis/{dashboardId}")))
                .isInstanceOf(SettingException.class);
        assertThatThrownBy(() -> cfg.set(ADMIN, "schedule.open-url", MAPPER.getNodeFactory().textNode("ftp://erp/{dashboardId}")))
                .isInstanceOf(SettingException.class);
        cfg.set(ADMIN, "schedule.open-url", MAPPER.getNodeFactory().textNode("https://erp.exemplo/paineis/{dashboardId}"));
        assertThat(cfg.get("t1", tech.integrall.archboard.core.configuracao.SettingsCatalog.SCHEDULE_OPEN_URL))
                .isEqualTo("https://erp.exemplo/paineis/{dashboardId}");
    }
}
