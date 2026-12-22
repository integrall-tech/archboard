package tech.integrall.archboard.core.agenda;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditEventTypes;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.erro.NotFoundException;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;
import tech.integrall.archboard.core.permissao.Action;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.ResourceRef;
import tech.integrall.archboard.core.permissao.ResourceType;

/**
 * Cadastro das agendas de envio (ADR-031, itens 1 e 10; spec scheduled-delivery, "Agenda por painel" e "Rotas e
 * permissão da agenda"). Tudo no tenant do escopo, com a ação {@code SCHEDULE} sobre o painel.
 */
public final class ScheduleService {

    /** Tipo de recurso nos erros e na auditoria. */
    public static final String RESOURCE = "schedule";

    /** Linhas do histórico devolvidas de uma vez. */
    public static final int HISTORY_LIMIT = 200;

    private final ScheduleStore store;
    private final DeliveryStore deliveries;
    private final DashboardStore dashboards;
    private final ScheduleAvailability availability;
    private final PermissionEvaluator permissions;
    private final TenantSettings settings;
    private final AuditSink audit;
    private final Clock clock;

    public ScheduleService(ScheduleStore store, DeliveryStore deliveries, DashboardStore dashboards,
                           ScheduleAvailability availability, PermissionEvaluator permissions, TenantSettings settings,
                           AuditSink audit, Clock clock) {
        this.store = Objects.requireNonNull(store, "store");
        this.deliveries = Objects.requireNonNull(deliveries, "deliveries");
        this.dashboards = Objects.requireNonNull(dashboards, "dashboards");
        this.availability = Objects.requireNonNull(availability, "availability");
        this.permissions = Objects.requireNonNull(permissions, "permissions");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Grupos, canais e formatos que o formulário da agenda oferece. */
    public ScheduleOptions options(Scope scope) {
        requireAvailable(scope.tenantId());
        require(scope, ResourceRef.collection(ResourceType.DASHBOARD));
        List<RecipientGroup> groups = availability.directory().orElseThrow().groups(scope.tenantId());
        List<ScheduleOptions.Channel> channels = availability.channels().stream()
                .map(c -> new ScheduleOptions.Channel(c.key(), c.name())).toList();
        return new ScheduleOptions(groups, channels, settings.get(scope.tenantId(), SettingsCatalog.SCHEDULE_FORMATS),
                settings.get(scope.tenantId(), SettingsCatalog.SCHEDULE_TIMEZONE));
    }

    public List<Schedule> list(Scope scope, String dashboardId) {
        requireAvailable(scope.tenantId());
        requireDashboard(scope, dashboardId);
        return store.list(scope.tenantId(), dashboardId);
    }

    public Schedule get(Scope scope, String id) {
        requireAvailable(scope.tenantId());
        Schedule s = find(scope, id);
        requireDashboard(scope, s.dashboardId());
        return s;
    }

    /** Histórico da agenda, do mais recente ao mais antigo (spec scheduled-delivery, "Consulta do histórico"). */
    public List<DeliveryRecord> deliveries(Scope scope, String id) {
        requireAvailable(scope.tenantId());
        Schedule s = find(scope, id);
        requireDashboard(scope, s.dashboardId());
        return deliveries.list(scope.tenantId(), id, HISTORY_LIMIT);
    }

    /** Se a agenda está disponível no tenant: para {@code /settings/effective} (spec, "Disponibilidade"). */
    public boolean available(String tenantId) {
        return availability.installed() && availability.available(tenantId) && store != ScheduleStore.UNAVAILABLE
                && deliveries != DeliveryStore.UNAVAILABLE;
    }

    public Schedule create(Scope scope, String dashboardId, ScheduleInput input) {
        requireAvailable(scope.tenantId());
        requireDashboard(scope, dashboardId);
        Parsed p = parse(scope.tenantId(), input);
        requireOpenUrl(scope.tenantId());
        requireBelowLimit(scope.tenantId());
        Instant now = clock.instant();
        Schedule s = store.save(new Schedule(UUID.randomUUID().toString(), scope.tenantId(), dashboardId, p.recurrence,
                p.format, p.groups, p.channel, true, p.recurrence.next(now, zone(scope.tenantId())), scope.userId(), now, now));
        record(scope, AuditEventTypes.SCHEDULE_CREATED, s, now);
        return s;
    }

    public Schedule update(Scope scope, String id, ScheduleInput input) {
        requireAvailable(scope.tenantId());
        Schedule current = find(scope, id);
        requireDashboard(scope, current.dashboardId());
        Parsed p = parse(scope.tenantId(), input);
        requireOpenUrl(scope.tenantId());
        Instant now = clock.instant();
        Instant next = current.active() ? p.recurrence.next(now, zone(scope.tenantId())) : null;
        Schedule s = store.save(new Schedule(current.id(), current.tenantId(), current.dashboardId(), p.recurrence, p.format,
                p.groups, p.channel, current.active(), next, current.createdBy(), current.createdAt(), now));
        record(scope, AuditEventTypes.SCHEDULE_UPDATED, s, now);
        return s;
    }

    /** Pausa: nada é enviado nem registrado até retomar (cenário "Agenda pausada"). */
    public Schedule pause(Scope scope, String id) {
        requireAvailable(scope.tenantId());
        Schedule current = find(scope, id);
        requireDashboard(scope, current.dashboardId());
        if (!current.active()) {
            return current;
        }
        Instant now = clock.instant();
        Schedule s = store.save(withState(current, false, null, now));
        record(scope, AuditEventTypes.SCHEDULE_PAUSED, s, now);
        return s;
    }

    /** Retoma: a próxima ocorrência é calculada a partir de agora. */
    public Schedule resume(Scope scope, String id) {
        requireAvailable(scope.tenantId());
        Schedule current = find(scope, id);
        requireDashboard(scope, current.dashboardId());
        if (current.active()) {
            return current;
        }
        requireBelowLimit(scope.tenantId());
        Instant now = clock.instant();
        Schedule s = store.save(withState(current, true, current.recurrence().next(now, zone(scope.tenantId())), now));
        record(scope, AuditEventTypes.SCHEDULE_RESUMED, s, now);
        return s;
    }

    public void delete(Scope scope, String id) {
        requireAvailable(scope.tenantId());
        Schedule current = find(scope, id);
        requireDashboard(scope, current.dashboardId());
        store.delete(scope.tenantId(), id);
        record(scope, AuditEventTypes.SCHEDULE_DELETED, current, clock.instant());
    }

    /** Fuso do tenant; texto inválido vindo de um {@code SettingsProvider} do hospedeiro é recusado. */
    public ZoneId zone(String tenantId) {
        String text = settings.get(tenantId, SettingsCatalog.SCHEDULE_TIMEZONE);
        ZoneId zone = text == null ? null : ScheduleSettingsValidator.zone(text);
        if (zone == null) {
            throw new ScheduleException(ScheduleException.TIMEZONE_INVALID, Map.of("value", String.valueOf(text)));
        }
        return zone;
    }

    // ---------------------------------------------------------------------------------------------

    private record Parsed(Recurrence recurrence, ScheduleFormat format, List<String> groups, String channel) {
    }

    private Parsed parse(String tenantId, ScheduleInput in) {
        if (in == null) {
            throw invalid("body");
        }
        Frequency frequency = Frequency.of(in.frequency()).orElseThrow(() -> invalid("frequency"));
        LocalTime time;
        try {
            time = in.time() == null ? null : LocalTime.parse(in.time());
        } catch (DateTimeParseException e) {
            time = null;
        }
        if (time == null || time.getSecond() != 0 || time.getNano() != 0) {
            throw invalid("time");
        }
        DayOfWeek dayOfWeek = null;
        if (frequency == Frequency.WEEKLY) {
            try {
                dayOfWeek = DayOfWeek.valueOf(String.valueOf(in.dayOfWeek()).toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw invalid("dayOfWeek");
            }
        }
        Integer dayOfMonth = null;
        if (frequency == Frequency.MONTHLY) {
            dayOfMonth = in.dayOfMonth();
            if (dayOfMonth == null || dayOfMonth < Recurrence.LAST_DAY || dayOfMonth > 28) {
                throw invalid("dayOfMonth");
            }
        }
        Recurrence recurrence = new Recurrence(frequency, dayOfWeek, dayOfMonth, time);

        ScheduleFormat format = ScheduleFormat.of(in.format()).orElseThrow(() -> invalid("format"));
        List<String> allowed = settings.get(tenantId, SettingsCatalog.SCHEDULE_FORMATS);
        if (!allowed.contains(format.value())) {
            throw new ScheduleException(ScheduleException.FORMAT_NOT_ALLOWED,
                    Map.of("format", format.value(), "allowed", String.join(", ", allowed)));
        }

        if (in.groups() == null || in.groups().isEmpty() || in.groups().stream().anyMatch(g -> g == null || g.isBlank())) {
            throw invalid("groups");
        }
        List<String> groups = new ArrayList<>(new LinkedHashSet<>(in.groups()));
        Set<String> known = new LinkedHashSet<>();
        availability.directory().orElseThrow().groups(tenantId).forEach(g -> known.add(g.id()));
        for (String g : groups) {
            if (!known.contains(g)) {
                throw new ScheduleException(ScheduleException.GROUP_UNKNOWN, Map.of("group", g));
            }
        }

        if (in.channel() == null || in.channel().isBlank()) {
            throw invalid("channel");
        }
        if (availability.channel(in.channel()).isEmpty()) {
            throw new ScheduleException(ScheduleException.CHANNEL_UNKNOWN, Map.of("channel", in.channel()));
        }
        zone(tenantId);
        return new Parsed(recurrence, format, List.copyOf(groups), in.channel());
    }

    private void requireAvailable(String tenantId) {
        if (!availability.installed() || store == ScheduleStore.UNAVAILABLE || deliveries == DeliveryStore.UNAVAILABLE) {
            throw new ScheduleException(ScheduleException.UNAVAILABLE, Map.of());
        }
        if (!availability.available(tenantId)) {
            throw new ScheduleException(ScheduleException.DISABLED, Map.of());
        }
    }

    private void requireDashboard(Scope scope, String dashboardId) {
        if (dashboardId == null || dashboards.find(scope.tenantId(), dashboardId).isEmpty()) {
            throw new NotFoundException("dashboard", dashboardId);
        }
        require(scope, ResourceRef.of(ResourceType.DASHBOARD, dashboardId));
    }

    private void require(Scope scope, ResourceRef ref) {
        if (!permissions.can(scope, Action.SCHEDULE, ref)) {
            throw new PermissionDeniedException(Action.SCHEDULE.name(), ResourceType.DASHBOARD.name());
        }
    }

    private void requireOpenUrl(String tenantId) {
        String url = settings.get(tenantId, SettingsCatalog.SCHEDULE_OPEN_URL);
        if (url == null || url.isBlank()) {
            throw new ScheduleException(ScheduleException.OPEN_URL_MISSING, Map.of());
        }
    }

    private void requireBelowLimit(String tenantId) {
        int max = settings.get(tenantId, SettingsCatalog.SCHEDULE_MAX_PER_TENANT);
        if (store.countActive(tenantId) >= max) {
            throw new ScheduleException(ScheduleException.LIMIT, Map.of("max", max));
        }
    }

    private Schedule find(Scope scope, String id) {
        return store.find(scope.tenantId(), id).orElseThrow(() -> new NotFoundException(RESOURCE, id));
    }

    private static Schedule withState(Schedule s, boolean active, Instant next, Instant now) {
        return new Schedule(s.id(), s.tenantId(), s.dashboardId(), s.recurrence(), s.format(), s.groups(), s.channel(), active,
                next, s.createdBy(), s.createdAt(), now);
    }

    private static ScheduleException invalid(String field) {
        return new ScheduleException(ScheduleException.REQUEST_INVALID, Map.of("field", field));
    }

    private void record(Scope scope, String type, Schedule s, Instant now) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("dashboardId", s.dashboardId());
        details.put("frequency", s.recurrence().frequency().value());
        details.put("format", s.format().value());
        details.put("groups", s.groups());
        details.put("channel", s.channel());
        details.put("active", s.active());
        audit.record(new AuditEvent(type, scope.tenantId(), scope.userId(), now, RESOURCE, s.id(), details));
    }
}
