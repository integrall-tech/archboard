package tech.integrall.archboard.core.agenda;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.auditoria.AuditEvent;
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
import tech.integrall.archboard.core.painel.armazenamento.InMemoryDashboardStore;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.permissao.Roles;

/** Tarefas 2.3 e 2.7 (cadastro e auditoria): spec scheduled-delivery, "Agenda por painel" e "Rotas e permissão". */
class ScheduleServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-21T12:00:00Z");
    private static final Scope PUBLICADOR = new Scope("t1", "pia", Set.of(Roles.DASH_PUBLISHER), Map.of());
    private static final Scope AUTOR = new Scope("t1", "abel", Set.of(Roles.DASH_AUTHOR), Map.of());
    private static final Scope OUTRO_TENANT = new Scope("t2", "bia", Set.of(Roles.DASH_PUBLISHER), Map.of());

    private final Clock relogio = Clock.fixed(AGORA, ZoneOffset.UTC);
    private final InMemoryScheduleStore agendas = new InMemoryScheduleStore();
    private final InMemoryDeliveryStore historico = new InMemoryDeliveryStore();
    private final InMemoryDashboardStore paineis = new InMemoryDashboardStore();
    private final RecordingAuditSink auditoria = new RecordingAuditSink();

    private final RecipientDirectory diretorio = new RecipientDirectory() {
        @Override
        public List<RecipientGroup> groups(String tenantId) {
            return List.of(new RecipientGroup("rev-a", "Revenda A"), new RecipientGroup("rev-b", "Revenda B"));
        }

        @Override
        public List<String> members(String tenantId, String groupId) {
            return List.of();
        }
    };
    private final DeliveryChannel email = new DeliveryChannel() {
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

    private ScheduleService servico(Map<String, String> extra) {
        Map<String, String> inst = new HashMap<>(Map.of("schedule.available", "true",
                "tenant-defaults.schedule.enabled", "true",
                "tenant-defaults.schedule.open-url", "https://erp.exemplo/paineis/{dashboardId}"));
        inst.putAll(extra);
        InstallationSettings i = InstallationSettings.from(inst);
        TenantSettings cfg = new TenantSettings(new DefaultSettingsProvider(new InMemoryTenantSettingStore(), i, relogio), i,
                new RolePermissionEvaluator(), auditoria, relogio, List.of());
        ScheduleAvailability disp = new ScheduleAvailability(cfg, diretorio, (t, u) -> Optional.empty(), List.of(email),
                r -> new RenderedFile(new byte[0], "image/png"));
        return new ScheduleService(agendas, historico, paineis, disp, new RolePermissionEvaluator(), cfg, auditoria, relogio);
    }

    private final ScheduleService servico;

    ScheduleServiceTest() {
        paineis.insert("t1", new DashboardDraft("d1", "Devoluções", "{}", AGORA, "pia", AGORA, "pia", null));
        paineis.insert("t2", new DashboardDraft("d2", "Outro", "{}", AGORA, "bia", AGORA, "bia", null));
        servico = servico(Map.of());
    }

    private static ScheduleInput diaria(String format, List<String> grupos, String canal) {
        return new ScheduleInput("daily", null, null, "07:00", format, grupos, canal);
    }

    private static void recusa(Runnable r, String codigo) {
        assertThatThrownBy(r::run).isInstanceOfSatisfying(ScheduleException.class, e -> assertThat(e.code()).isEqualTo(codigo));
    }

    // Cenário: Hora no fuso do tenant (padrão America/Sao_Paulo).
    @Test
    void criaComAProximaOcorrenciaNoFusoDoTenantEAuditoria() {
        Schedule s = servico.create(PUBLICADOR, "d1", diaria("pdf", List.of("rev-a", "rev-b", "rev-a"), "email"));
        assertThat(s.active()).isTrue();
        assertThat(s.nextRunAt()).isEqualTo(Instant.parse("2026-12-22T10:00:00Z"));
        assertThat(s.groups()).containsExactly("rev-a", "rev-b");
        assertThat(servico.list(PUBLICADOR, "d1")).extracting(Schedule::id).containsExactly(s.id());
        AuditEvent e = auditoria.events().get(auditoria.events().size() - 1);
        assertThat(e.type()).isEqualTo(AuditEventTypes.SCHEDULE_CREATED);
        assertThat(e.details()).containsEntry("dashboardId", "d1").containsEntry("format", "pdf");
    }

    @Test
    void semanalEMensalPelosCamposDoPedido() {
        Schedule semanal = servico.create(PUBLICADOR, "d1",
                new ScheduleInput("weekly", "monday", null, "07:00", "png", List.of("rev-a"), "email"));
        assertThat(semanal.recurrence().dayOfWeek()).isEqualTo(DayOfWeek.MONDAY);
        assertThat(semanal.nextRunAt()).isEqualTo(Instant.parse("2026-12-28T10:00:00Z"));
        Schedule mensal = servico.create(PUBLICADOR, "d1",
                new ScheduleInput("monthly", null, 0, "18:00", "png", List.of("rev-a"), "email"));
        assertThat(mensal.nextRunAt()).isEqualTo(Instant.parse("2026-12-31T21:00:00Z"));
    }

    @Test
    void pedidoInvalidoDizOCampo() {
        assertThatThrownBy(() -> servico.create(PUBLICADOR, "d1", new ScheduleInput("hourly", null, null, "07:00", "png", List.of("rev-a"), "email")))
                .isInstanceOfSatisfying(ScheduleException.class, e -> assertThat(e.params()).containsEntry("field", "frequency"));
        assertThatThrownBy(() -> servico.create(PUBLICADOR, "d1", new ScheduleInput("weekly", "feira", null, "07:00", "png", List.of("rev-a"), "email")))
                .isInstanceOfSatisfying(ScheduleException.class, e -> assertThat(e.params()).containsEntry("field", "dayOfWeek"));
        assertThatThrownBy(() -> servico.create(PUBLICADOR, "d1", new ScheduleInput("monthly", null, 31, "07:00", "png", List.of("rev-a"), "email")))
                .isInstanceOfSatisfying(ScheduleException.class, e -> assertThat(e.params()).containsEntry("field", "dayOfMonth"));
        assertThatThrownBy(() -> servico.create(PUBLICADOR, "d1", diaria("png", List.of(), "email")))
                .isInstanceOfSatisfying(ScheduleException.class, e -> assertThat(e.params()).containsEntry("field", "groups"));
        assertThatThrownBy(() -> servico.create(PUBLICADOR, "d1", new ScheduleInput("daily", null, null, "7h", "png", List.of("rev-a"), "email")))
                .isInstanceOfSatisfying(ScheduleException.class, e -> assertThat(e.params()).containsEntry("field", "time"));
    }

    @Test
    void formatoGrupoECanalPrecisamExistir() {
        ScheduleService soImagem = servico(Map.of("tenant-defaults.schedule.formats", "png"));
        recusa(() -> soImagem.create(PUBLICADOR, "d1", diaria("pdf", List.of("rev-a"), "email")), ScheduleException.FORMAT_NOT_ALLOWED);
        recusa(() -> servico.create(PUBLICADOR, "d1", diaria("png", List.of("rev-z"), "email")), ScheduleException.GROUP_UNKNOWN);
        recusa(() -> servico.create(PUBLICADOR, "d1", diaria("png", List.of("rev-a"), "sms")), ScheduleException.CHANNEL_UNKNOWN);
        assertThat(agendas.countActive("t1")).isZero();
    }

    @Test
    void semEnderecoDoPainelEAcimaDoLimiteERecusado() {
        ScheduleService semEndereco = servico(Map.of("tenant-defaults.schedule.open-url", ""));
        recusa(() -> semEndereco.create(PUBLICADOR, "d1", diaria("png", List.of("rev-a"), "email")), ScheduleException.OPEN_URL_MISSING);
        ScheduleService limite = servico(Map.of("tenant-defaults.schedule.max-per-tenant", "1"));
        Schedule primeira = limite.create(PUBLICADOR, "d1", diaria("png", List.of("rev-a"), "email"));
        recusa(() -> limite.create(PUBLICADOR, "d1", diaria("png", List.of("rev-a"), "email")), ScheduleException.LIMIT);
        // Pausada não conta; retomar volta a conferir o limite.
        limite.pause(PUBLICADOR, primeira.id());
        Schedule segunda = limite.create(PUBLICADOR, "d1", diaria("png", List.of("rev-b"), "email"));
        recusa(() -> limite.resume(PUBLICADOR, primeira.id()), ScheduleException.LIMIT);
        assertThat(segunda.active()).isTrue();
    }

    // Cenário: Agenda pausada.
    @Test
    void pausarTiraAProximaOcorrenciaERetomarRecalculaDeAgora() {
        Schedule s = servico.create(PUBLICADOR, "d1", diaria("png", List.of("rev-a"), "email"));
        Schedule pausada = servico.pause(PUBLICADOR, s.id());
        assertThat(pausada.active()).isFalse();
        assertThat(pausada.nextRunAt()).isNull();
        Schedule retomada = servico.resume(PUBLICADOR, s.id());
        assertThat(retomada.nextRunAt()).isEqualTo(Instant.parse("2026-12-22T10:00:00Z"));
        Schedule alterada = servico.update(PUBLICADOR, s.id(), diaria("pdf", List.of("rev-b"), "email"));
        assertThat(alterada.format()).isEqualTo(ScheduleFormat.PDF);
        assertThat(alterada.createdAt()).isEqualTo(s.createdAt());
        servico.delete(PUBLICADOR, s.id());
        assertThat(servico.list(PUBLICADOR, "d1")).isEmpty();
        assertThat(auditoria.events()).extracting(AuditEvent::type).containsSubsequence(AuditEventTypes.SCHEDULE_CREATED,
                AuditEventTypes.SCHEDULE_PAUSED, AuditEventTypes.SCHEDULE_RESUMED, AuditEventTypes.SCHEDULE_UPDATED,
                AuditEventTypes.SCHEDULE_DELETED);
    }

    // Cenário: Autor sem permissão de agendar.
    @Test
    void autorNaoAgenda() {
        assertThatThrownBy(() -> servico.create(AUTOR, "d1", diaria("png", List.of("rev-a"), "email")))
                .isInstanceOf(PermissionDeniedException.class);
        assertThat(agendas.countActive("t1")).isZero();
    }

    // Cenário: Agenda de outro tenant.
    @Test
    void outroTenantNaoVeAAgenda() {
        Schedule s = servico.create(PUBLICADOR, "d1", diaria("png", List.of("rev-a"), "email"));
        assertThatThrownBy(() -> servico.get(OUTRO_TENANT, s.id())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> servico.delete(OUTRO_TENANT, s.id())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> servico.create(OUTRO_TENANT, "d1", diaria("png", List.of("rev-a"), "email")))
                .isInstanceOf(NotFoundException.class);
        assertThat(servico.get(PUBLICADOR, s.id())).isEqualTo(s);
    }

    // Cenário: Consulta do histórico; e armazenamento ausente.
    @Test
    void historicoPeloPublicadorEArmazenamentoAusente() {
        Schedule s = servico.create(PUBLICADOR, "d1", diaria("png", List.of("rev-a"), "email"));
        historico.append(new DeliveryRecord("h1", "t1", s.id(), AGORA, AGORA, AGORA, "r1", 1, "rev-a", 2, 1, DeliveryStatus.SENT,
                null, null, null));
        assertThat(servico.deliveries(PUBLICADOR, s.id())).extracting(DeliveryRecord::id).containsExactly("h1");
        assertThatThrownBy(() -> servico.deliveries(AUTOR, s.id())).isInstanceOf(PermissionDeniedException.class);
        assertThatThrownBy(() -> servico.deliveries(OUTRO_TENANT, s.id())).isInstanceOf(NotFoundException.class);
        assertThat(servico.available("t1")).isTrue();
    }

    @Test
    void indisponivelOuDesligado() {
        recusa(() -> servico(Map.of("schedule.available", "false")).list(PUBLICADOR, "d1"), ScheduleException.UNAVAILABLE);
        recusa(() -> servico(Map.of("tenant-defaults.schedule.enabled", "false")).list(PUBLICADOR, "d1"), ScheduleException.DISABLED);
    }

    @Test
    void opcoesDoFormulario() {
        ScheduleOptions o = servico.options(PUBLICADOR);
        assertThat(o.groups()).extracting(RecipientGroup::id).containsExactly("rev-a", "rev-b");
        assertThat(o.channels()).containsExactly(new ScheduleOptions.Channel("email", "E-mail"));
        assertThat(o.formats()).containsExactly("png", "pdf");
        assertThat(o.timezone()).isEqualTo("America/Sao_Paulo");
        assertThatThrownBy(() -> servico.options(AUTOR)).isInstanceOf(PermissionDeniedException.class);
    }
}
