package tech.integrall.archboard.core.agenda;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditEventTypes;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.catalogo.DatasetService;
import tech.integrall.archboard.core.dados.definicao.DatasetType;
import tech.integrall.archboard.core.erro.ArchBoardException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;
import tech.integrall.archboard.core.painel.armazenamento.DashboardRelease;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;

/**
 * Executa as ocorrências vencidas e as novas tentativas (ADR-031, itens 3, 8 e 9; spec scheduled-delivery). O starter
 * chama {@link #runDue()} e {@link #runRetries()} a cada {@code schedule.poll-interval}.
 *
 * <p>Cada ocorrência gera um desenho por grupo e por escopo distinto: destinatários do mesmo grupo com o mesmo tenant,
 * papéis e atributos compartilham o desenho. Quando um dataset da publicação pode filtrar pelo usuário (dataset em
 * processo, ou definição que cita {@code userId}), o desenho passa a ser por pessoa.
 */
public final class ScheduleRunner {

    /** Publicação vigente ausente: nada é enviado. */
    public static final String NO_RELEASE = "schedule.no-release";
    /** Acima de {@code schedule.max-recipients}: a ocorrência falha sem enviar. */
    public static final String TOO_MANY_RECIPIENTS = "schedule.too-many-recipients";
    /** Nenhum membro do grupo pode receber (desconhecido, inativo ou sem acesso). */
    public static final String NO_RECIPIENTS = "schedule.no-recipients";
    /** Ocorrência vencida enquanto a instalação estava parada; só a mais recente é enviada. */
    public static final String MISSED = "schedule.missed";
    /** O canal falhou ou lançou exceção. */
    public static final String CHANNEL_FAILED = "schedule.channel.failed";
    /** Função desligada no tenant ou na instalação na hora da ocorrência. */
    public static final String OFF = "schedule.off";
    /** Falha inesperada. */
    public static final String FAILED = "schedule.failed";
    /** Chave do texto padrão da mensagem nos resource bundles. */
    public static final String MESSAGE_KEY = "schedule.delivery.message";

    private static final int BATCH = 50;
    private static final String AUDIT_USER_PREFIX = "schedule:";
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final ScheduleStore schedules;
    private final DeliveryStore deliveries;
    private final DashboardStore dashboards;
    private final DashboardService access;
    private final DatasetService datasets;
    private final ScheduleAvailability availability;
    private final RenderTicketService tickets;
    private final ScheduleService service;
    private final TenantSettings settings;
    private final AuditSink audit;
    private final Clock clock;

    public ScheduleRunner(ScheduleStore schedules, DeliveryStore deliveries, DashboardStore dashboards,
                          DashboardService access, DatasetService datasets, ScheduleAvailability availability,
                          RenderTicketService tickets, ScheduleService service, TenantSettings settings, AuditSink audit,
                          Clock clock) {
        this.schedules = Objects.requireNonNull(schedules, "schedules");
        this.deliveries = Objects.requireNonNull(deliveries, "deliveries");
        this.dashboards = Objects.requireNonNull(dashboards, "dashboards");
        this.access = Objects.requireNonNull(access, "access");
        this.datasets = Objects.requireNonNull(datasets, "datasets");
        this.availability = Objects.requireNonNull(availability, "availability");
        this.tickets = Objects.requireNonNull(tickets, "tickets");
        this.service = Objects.requireNonNull(service, "service");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Executa as ocorrências vencidas; devolve quantas esta instância reservou. */
    public int runDue() {
        if (!availability.installed()) {
            return 0;
        }
        Instant now = clock.instant();
        int ran = 0;
        for (Schedule s : schedules.due(now, BATCH)) {
            ZoneId zone;
            try {
                zone = service.zone(s.tenantId());
            } catch (ScheduleException e) {
                zone = ZoneId.of("UTC");
            }
            // A ocorrência vencida mais recente; as anteriores ficam como puladas (cenário "Instalação parada").
            List<Instant> missed = new ArrayList<>();
            Instant occurrence = s.nextRunAt();
            Instant next = s.recurrence().next(occurrence, zone);
            while (!next.isAfter(now)) {
                missed.add(occurrence);
                occurrence = next;
                next = s.recurrence().next(occurrence, zone);
            }
            if (!schedules.advance(s.tenantId(), s.id(), s.nextRunAt(), next)) {
                continue;
            }
            ran++;
            for (Instant m : missed) {
                record(s, m, now, null, null, null, 0, 1, DeliveryStatus.SKIPPED, MISSED, null, null);
            }
            runOccurrence(s, occurrence, 1, null);
        }
        return ran;
    }

    /** Executa as novas tentativas vencidas; devolve quantas esta instância reservou. */
    public int runRetries() {
        if (!availability.installed()) {
            return 0;
        }
        int ran = 0;
        for (DeliveryRecord r : deliveries.dueRetries(clock.instant(), BATCH)) {
            if (!deliveries.claimRetry(r.tenantId(), r.id())) {
                continue;
            }
            ran++;
            // Agenda excluída ou pausada não tenta de novo.
            Optional<Schedule> s = schedules.find(r.tenantId(), r.scheduleId()).filter(Schedule::active);
            s.ifPresent(schedule -> runOccurrence(schedule, r.occurrence(), r.attempt() + 1, new Unit(r.groupId(), r.renderKey())));
        }
        return ran;
    }

    /** Apaga o histórico mais antigo que {@code schedule.history-days}. */
    public int purgeHistory() {
        int days = settings.installation().get(SettingsCatalog.SCHEDULE_HISTORY_DAYS);
        return deliveries.purge(clock.instant().minus(Duration.ofDays(days)));
    }

    // ---------------------------------------------------------------------------------------------

    /** Um desenho: grupo e resumo do escopo. */
    private record Unit(String groupId, String renderKey) {
    }

    private record Target(Unit unit, Scope scope, String locale, List<String> users) {
    }

    /**
     * @param only na nova tentativa, só o desenho que falhou; {@code null} na primeira
     */
    void runOccurrence(Schedule s, Instant occurrence, int attempt, Unit only) {
        Instant started = clock.instant();
        String tenant = s.tenantId();
        if (!availability.available(tenant)) {
            record(s, occurrence, started, null, null, only == null ? null : only.groupId(), 0, attempt,
                    DeliveryStatus.SKIPPED, OFF, null, null);
            return;
        }
        Optional<DashboardDraft> dashboard = dashboards.find(tenant, s.dashboardId());
        Optional<DashboardRelease> release = dashboard.map(DashboardDraft::activeReleaseId)
                .flatMap(id -> dashboards.release(tenant, id));
        if (release.isEmpty()) {
            record(s, occurrence, started, null, null, only == null ? null : only.groupId(), 0, attempt,
                    DeliveryStatus.SKIPPED, NO_RELEASE, null, null);
            return;
        }
        DashboardRelease rel = release.get();
        boolean perUser = perUser(tenant, rel);

        RecipientDirectory directory = availability.directory().orElseThrow();
        UserScopeResolver users = availability.users().orElseThrow();
        List<String> groups = only == null ? s.groups() : List.of(only.groupId());
        Map<String, List<String>> members = new LinkedHashMap<>();
        Set<String> everyone = new LinkedHashSet<>();
        for (String g : groups) {
            List<String> m = directory.members(tenant, g);
            members.put(g, m == null ? List.of() : m);
            everyone.addAll(members.get(g));
        }
        int max = settings.get(tenant, SettingsCatalog.SCHEDULE_MAX_RECIPIENTS);
        if (everyone.size() > max) {
            record(s, occurrence, started, rel.id(), rel.number(), only == null ? null : only.groupId(), everyone.size(),
                    attempt, DeliveryStatus.FAILED, TOO_MANY_RECIPIENTS, null, null);
            return;
        }

        for (Map.Entry<String, List<String>> g : members.entrySet()) {
            Map<String, Target> targets = new LinkedHashMap<>();
            for (String user : g.getValue()) {
                Optional<Scope> scope = users.resolve(tenant, user)
                        .filter(sc -> tenant.equals(sc.tenantId()) && user.equals(sc.userId()));
                if (scope.isEmpty() || !canSee(scope.get(), rel)) {
                    continue;
                }
                String locale = localeOf(directory, tenant, user);
                String key = renderKey(scope.get(), perUser, locale);
                if (only != null && !key.equals(only.renderKey())) {
                    continue;
                }
                targets.computeIfAbsent(key, k -> new Target(new Unit(g.getKey(), k), scope.get(), locale, new ArrayList<>()))
                        .users().add(user);
            }
            if (targets.isEmpty()) {
                record(s, occurrence, started, rel.id(), rel.number(), g.getKey(), 0, attempt, DeliveryStatus.SKIPPED,
                        NO_RECIPIENTS, only == null ? null : only.renderKey(), null);
                continue;
            }
            for (Target t : targets.values()) {
                deliver(s, occurrence, attempt, rel, dashboard.get().name(), t);
            }
        }
    }

    private void deliver(Schedule s, Instant occurrence, int attempt, DashboardRelease rel, String title, Target t) {
        Instant started = clock.instant();
        String tenant = s.tenantId();
        Duration timeout = settings.installation().get(SettingsCatalog.RENDER_TIMEOUT);
        String token = tickets.issue(tenant, rel.id(), t.scope(), timeout);
        DeliveryStatus status;
        String code = null;
        String detail = null;
        try {
            RenderedFile file = availability.renderer().orElseThrow().render(new RenderRequest(tenant, rel.id(), token,
                    s.format(), settings.get(tenant, SettingsCatalog.RENDER_VIEWPORT_WIDTH), timeout, t.locale()));
            DeliveryChannel channel = availability.channel(s.channel()).orElse(null);
            if (channel == null) {
                status = DeliveryStatus.FAILED;
                code = ScheduleException.CHANNEL_UNKNOWN;
            } else {
                DeliveryResult result;
                try {
                    Map<String, String> locales = new LinkedHashMap<>();
                    t.users().forEach(u -> locales.put(u, t.locale()));
                    result = channel.deliver(new Delivery(tenant, s.id(), occurrence, attempt, t.users(), locales, title,
                            link(tenant, s.dashboardId(), rel.id()), file, fileName(title, occurrence, s), MESSAGE_KEY));
                } catch (RuntimeException e) {
                    result = DeliveryResult.failed(CHANNEL_FAILED);
                }
                if (result == null) {
                    result = DeliveryResult.failed(CHANNEL_FAILED);
                }
                if (result.ok()) {
                    status = DeliveryStatus.SENT;
                } else if (result.delivered() > 0) {
                    status = DeliveryStatus.PARTIAL;
                    code = result.errorCode();
                } else {
                    status = DeliveryStatus.FAILED;
                    code = result.errorCode();
                }
            }
        } catch (ArchBoardException e) {
            status = DeliveryStatus.FAILED;
            code = e.code();
            if (e instanceof RenderException) {
                detail = detailCode(e.params().get(RenderException.DETAIL_PARAM));
            }
        } catch (RuntimeException e) {
            status = DeliveryStatus.FAILED;
            code = FAILED;
        } finally {
            tickets.revoke(token);
        }
        Instant retryAt = null;
        if (status == DeliveryStatus.FAILED && attempt < maxAttempts(tenant)) {
            retryAt = clock.instant().plus(settings.get(tenant, SettingsCatalog.SCHEDULE_RETRY_INTERVAL));
        }
        record(s, occurrence, started, rel.id(), rel.number(), t.unit().groupId(), t.users().size(), attempt, status, code,
                t.unit().renderKey(), retryAt, detail);
    }

    /** Formato dos códigos do ArchBoard: minúsculas, dígitos e hífen, em partes separadas por ponto. */
    private static final java.util.regex.Pattern CODE = java.util.regex.Pattern.compile("[a-z0-9-]+(\\.[a-z0-9-]+)+");

    /**
     * O código que a página de desenho informou, só no formato dos códigos e com até 100 caracteres; qualquer outra
     * coisa fica {@code null} (ADR-031, adendo de 22/12/2026, item 4).
     */
    static String detailCode(Object value) {
        if (!(value instanceof String code) || code.length() > 100 || !CODE.matcher(code).matches()) {
            return null;
        }
        return code;
    }

    /** Idioma do destinatário pelo diretório do hospedeiro, entre os da instalação; falha do diretório vale o padrão. */
    private String localeOf(RecipientDirectory directory, String tenant, String user) {
        Optional<String> requested;
        try {
            requested = directory.locale(tenant, user);
        } catch (RuntimeException e) {
            requested = Optional.empty();
        }
        return chooseLocale(requested == null ? null : requested.orElse(null),
                settings.installation().get(SettingsCatalog.LOCALES),
                settings.installation().get(SettingsCatalog.DEFAULT_LOCALE));
    }

    /**
     * O idioma pedido, se estiver em {@code available}: primeiro o código inteiro, depois só a língua ({@code es-AR}
     * casa com o primeiro que começa por {@code es}). Sem ele, {@code fallback}.
     */
    static String chooseLocale(String requested, List<String> available, String fallback) {
        if (requested == null || requested.isBlank() || available == null) {
            return fallback;
        }
        String wanted = requested.trim().replace('_', '-');
        for (String a : available) {
            if (a.equalsIgnoreCase(wanted)) {
                return a;
            }
        }
        String language = wanted.split("-", 2)[0];
        for (String a : available) {
            if (a.split("-", 2)[0].equalsIgnoreCase(language)) {
                return a;
            }
        }
        return fallback;
    }

    private int maxAttempts(String tenantId) {
        return Math.min(settings.get(tenantId, SettingsCatalog.SCHEDULE_MAX_ATTEMPTS), SettingsCatalog.SCHEDULE_MAX_ATTEMPTS_CAP);
    }

    /** A mesma regra do visualizador ({@link DashboardService#release}): papel e destinos da publicação. */
    private boolean canSee(Scope scope, DashboardRelease release) {
        try {
            access.release(scope, release.id());
            return true;
        } catch (ArchBoardException e) {
            return false;
        }
    }

    /**
     * Se algum dataset da publicação pode filtrar pelo usuário: dataset em processo (recebe o escopo inteiro) ou
     * definição que cita {@code userId}. Dataset ausente do catálogo conta como sim, por segurança.
     */
    private boolean perUser(String tenantId, DashboardRelease release) {
        for (String key : release.datasets()) {
            var entry = datasets.resolve(tenantId, key);
            if (entry.isEmpty()) {
                return true;
            }
            var def = entry.get().definition();
            if (def.type() == DatasetType.PROVIDER || (def.definition() != null && def.definition().toString().contains("userId"))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Resumo SHA-256 do escopo e do idioma: tenant, papéis, atributos e idioma (e o usuário, quando o desenho é por
     * pessoa).
     */
    static String renderKey(Scope scope, boolean perUser, String locale) {
        StringBuilder sb = new StringBuilder(scope.tenantId()).append('|').append(new TreeSet<>(scope.roles())).append('|')
                .append(new TreeMap<>(scope.attributes())).append('|').append(locale);
        if (perUser) {
            sb.append('|').append(scope.userId());
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(sb.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }

    private String link(String tenantId, String dashboardId, String releaseId) {
        String url = settings.get(tenantId, SettingsCatalog.SCHEDULE_OPEN_URL);
        return url == null ? null : url.replace("{dashboardId}", dashboardId).replace("{releaseId}", releaseId);
    }

    private String fileName(String title, Instant occurrence, Schedule s) {
        ZoneId zone;
        try {
            zone = service.zone(s.tenantId());
        } catch (ScheduleException e) {
            zone = ZoneId.of("UTC");
        }
        String base = java.text.Normalizer.normalize(title, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replaceAll("[^A-Za-z0-9]+", "-").replaceAll("(^-|-$)", "").toLowerCase(java.util.Locale.ROOT);
        return (base.isEmpty() ? "painel" : base) + "-" + FILE_DATE.format(occurrence.atZone(zone)) + "." + s.format().value();
    }

    private void record(Schedule s, Instant occurrence, Instant started, String releaseId, Integer releaseNumber,
                        String groupId, int recipients, int attempt, DeliveryStatus status, String code, String renderKey,
                        Instant retryAt) {
        record(s, occurrence, started, releaseId, releaseNumber, groupId, recipients, attempt, status, code, renderKey, retryAt,
                null);
    }

    private void record(Schedule s, Instant occurrence, Instant started, String releaseId, Integer releaseNumber,
                        String groupId, int recipients, int attempt, DeliveryStatus status, String code, String renderKey,
                        Instant retryAt, String detail) {
        Instant finished = clock.instant();
        DeliveryRecord r = deliveries.append(new DeliveryRecord(UUID.randomUUID().toString(), s.tenantId(), s.id(), occurrence,
                started, finished, releaseId, releaseNumber, groupId, recipients, attempt, status, code, renderKey, retryAt,
                detail));
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("occurrence", occurrence.toString());
        details.put("status", status.value());
        details.put("attempt", attempt);
        details.put("recipients", recipients);
        if (groupId != null) {
            details.put("groupId", groupId);
        }
        if (releaseId != null) {
            details.put("releaseId", releaseId);
        }
        if (code != null) {
            details.put("code", code);
        }
        if (detail != null) {
            details.put("detailCode", detail);
        }
        audit.record(new AuditEvent(AuditEventTypes.SCHEDULE_DELIVERY, s.tenantId(), AUDIT_USER_PREFIX + s.id(), finished,
                ScheduleService.RESOURCE, s.id(), details));
        if (r == null) {
            throw new IllegalStateException("histórico não gravado");
        }
    }
}
