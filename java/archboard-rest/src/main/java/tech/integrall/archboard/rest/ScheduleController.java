package tech.integrall.archboard.rest;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tech.integrall.archboard.core.agenda.DeliveryRecord;
import tech.integrall.archboard.core.agenda.Schedule;
import tech.integrall.archboard.core.agenda.ScheduleException;
import tech.integrall.archboard.core.agenda.ScheduleInput;
import tech.integrall.archboard.core.agenda.ScheduleOptions;
import tech.integrall.archboard.core.agenda.ScheduleService;
import tech.integrall.archboard.core.escopo.Scope;
import tools.jackson.databind.JsonNode;

/**
 * Agendas de envio (ADR-031, item 10): {@code /schedules}, {@code /schedules/{id}/deliveries} e
 * {@code /schedules/options}. Só traduz HTTP; a regra está em {@link ScheduleService}.
 */
@ArchBoardApi
@RestController
@RequestMapping("/schedules")
public class ScheduleController {

    /** Agenda na API. */
    public record ScheduleView(String id, String dashboardId, String frequency, String dayOfWeek, Integer dayOfMonth,
                               String time, String format, List<String> groups, String channel, boolean active,
                               Instant nextRunAt, String createdBy, Instant createdAt, Instant updatedAt) {
    }

    /** Linha do histórico na API: sem arquivo, escopo, endereços nem usuários. */
    public record DeliveryView(String id, Instant occurrence, Instant startedAt, Instant finishedAt, String releaseId,
                               Integer releaseNumber, String groupId, int recipients, int attempt, String status,
                               String errorCode, Instant retryAt, String detailCode) {
    }

    private final ScheduleService schedules;

    public ScheduleController(ScheduleService schedules) {
        this.schedules = schedules;
    }

    @GetMapping("/options")
    public ScheduleOptions options(Scope scope) {
        return schedules.options(scope);
    }

    @GetMapping
    public List<ScheduleView> list(Scope scope, @RequestParam(value = "dashboardId", required = false) String dashboardId) {
        if (dashboardId == null || dashboardId.isBlank()) {
            throw new ScheduleException(ScheduleException.REQUEST_INVALID, Map.of("field", "dashboardId"));
        }
        return schedules.list(scope, dashboardId).stream().map(ScheduleController::view).toList();
    }

    /** Corpo: {@code dashboardId} e os campos de {@link ScheduleInput}. */
    @PostMapping
    public ResponseEntity<ScheduleView> create(Scope scope, @RequestBody JsonNode body) {
        String dashboardId = text(body, "dashboardId");
        if (dashboardId == null || dashboardId.isBlank()) {
            throw new ScheduleException(ScheduleException.REQUEST_INVALID, Map.of("field", "dashboardId"));
        }
        Schedule s = schedules.create(scope, dashboardId, input(body));
        return ResponseEntity.created(URI.create("schedules/" + s.id())).body(view(s));
    }

    @GetMapping("/{id}")
    public ScheduleView get(Scope scope, @PathVariable("id") String id) {
        return view(schedules.get(scope, id));
    }

    @PutMapping("/{id}")
    public ScheduleView update(Scope scope, @PathVariable("id") String id, @RequestBody JsonNode body) {
        return view(schedules.update(scope, id, input(body)));
    }

    @PostMapping("/{id}/pause")
    public ScheduleView pause(Scope scope, @PathVariable("id") String id) {
        return view(schedules.pause(scope, id));
    }

    @PostMapping("/{id}/resume")
    public ScheduleView resume(Scope scope, @PathVariable("id") String id) {
        return view(schedules.resume(scope, id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(Scope scope, @PathVariable("id") String id) {
        schedules.delete(scope, id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/deliveries")
    public List<DeliveryView> deliveries(Scope scope, @PathVariable("id") String id) {
        return schedules.deliveries(scope, id).stream().map(ScheduleController::view).toList();
    }

    static ScheduleView view(Schedule s) {
        var r = s.recurrence();
        return new ScheduleView(s.id(), s.dashboardId(), r.frequency().value(),
                r.dayOfWeek() == null ? null : r.dayOfWeek().name().toLowerCase(java.util.Locale.ROOT), r.dayOfMonth(),
                r.time().toString(), s.format().value(), s.groups(), s.channel(), s.active(), s.nextRunAt(), s.createdBy(),
                s.createdAt(), s.updatedAt());
    }

    static DeliveryView view(DeliveryRecord d) {
        return new DeliveryView(d.id(), d.occurrence(), d.startedAt(), d.finishedAt(), d.releaseId(), d.releaseNumber(),
                d.groupId(), d.recipients(), d.attempt(), d.status().value(), d.errorCode(), d.retryAt(), d.detailCode());
    }

    private static ScheduleInput input(JsonNode body) {
        if (body == null || !body.isObject()) {
            throw new ScheduleException(ScheduleException.REQUEST_INVALID, Map.of("field", "body"));
        }
        JsonNode dom = body.get("dayOfMonth");
        Integer dayOfMonth = null;
        if (dom != null && !dom.isNull()) {
            if (!dom.isIntegralNumber()) {
                throw new ScheduleException(ScheduleException.REQUEST_INVALID, Map.of("field", "dayOfMonth"));
            }
            dayOfMonth = dom.asInt();
        }
        List<String> groups = null;
        JsonNode g = body.get("groups");
        if (g != null && !g.isNull()) {
            if (!g.isArray()) {
                throw new ScheduleException(ScheduleException.REQUEST_INVALID, Map.of("field", "groups"));
            }
            groups = new ArrayList<>();
            for (JsonNode item : g) {
                if (!item.isString()) {
                    throw new ScheduleException(ScheduleException.REQUEST_INVALID, Map.of("field", "groups"));
                }
                groups.add(item.asString());
            }
        }
        return new ScheduleInput(text(body, "frequency"), text(body, "dayOfWeek"), dayOfMonth, text(body, "time"),
                text(body, "format"), groups, text(body, "channel"));
    }

    private static String text(JsonNode body, String field) {
        JsonNode n = body == null ? null : body.get(field);
        return n != null && n.isString() ? n.asString() : null;
    }
}
