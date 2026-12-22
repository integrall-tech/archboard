package tech.integrall.archboard.core.agenda;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Agendas em memória, para os testes do núcleo. */
public final class InMemoryScheduleStore implements ScheduleStore {

    private final Map<String, Schedule> byId = new LinkedHashMap<>();

    @Override
    public synchronized Schedule save(Schedule schedule) {
        byId.put(schedule.id(), schedule);
        return schedule;
    }

    @Override
    public synchronized Optional<Schedule> find(String tenantId, String id) {
        return Optional.ofNullable(byId.get(id)).filter(s -> s.tenantId().equals(tenantId));
    }

    @Override
    public synchronized List<Schedule> list(String tenantId, String dashboardId) {
        return byId.values().stream().filter(s -> s.tenantId().equals(tenantId) && s.dashboardId().equals(dashboardId))
                .sorted(Comparator.comparing(Schedule::createdAt)).toList();
    }

    @Override
    public synchronized int countActive(String tenantId) {
        return (int) byId.values().stream().filter(s -> s.tenantId().equals(tenantId) && s.active()).count();
    }

    @Override
    public synchronized boolean delete(String tenantId, String id) {
        return find(tenantId, id).map(s -> byId.remove(id) != null).orElse(false);
    }
}
