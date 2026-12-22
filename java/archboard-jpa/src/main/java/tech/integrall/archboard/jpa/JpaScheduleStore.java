package tech.integrall.archboard.jpa;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import tech.integrall.archboard.core.agenda.Frequency;
import tech.integrall.archboard.core.agenda.Recurrence;
import tech.integrall.archboard.core.agenda.Schedule;
import tech.integrall.archboard.core.agenda.ScheduleFormat;
import tech.integrall.archboard.core.agenda.ScheduleStore;
import tech.integrall.archboard.jpa.entidade.ScheduleEntity;
import tech.integrall.archboard.jpa.entidade.TenantKey;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@link ScheduleStore} padrão, na tabela {@code dashboard_schedule} (ADR-031). A reserva da ocorrência é uma
 * atualização condicional: só a instância que ainda vê o {@code next_run_at} lido consegue trocá-lo.
 */
public final class JpaScheduleStore implements ScheduleStore {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final TypeReference<List<String>> LISTA = new TypeReference<>() { };

    private final ArchBoardPersistence persistence;

    public JpaScheduleStore(ArchBoardPersistence persistence) {
        this.persistence = persistence;
    }

    @Override
    public Schedule save(Schedule s) {
        persistence.runInTransaction(em -> {
            ScheduleEntity e = em.find(ScheduleEntity.class, new TenantKey(s.tenantId(), s.id()));
            boolean novo = e == null;
            if (novo) {
                e = new ScheduleEntity();
                e.tenantId = s.tenantId();
                e.id = s.id();
            }
            Recurrence r = s.recurrence();
            e.dashboardId = s.dashboardId();
            e.frequency = r.frequency().value();
            e.dayOfWeek = r.dayOfWeek() == null ? null : r.dayOfWeek().name().toLowerCase(Locale.ROOT);
            e.dayOfMonth = r.dayOfMonth();
            e.runTime = r.time().toString();
            e.format = s.format().value();
            e.groupsJson = MAPPER.writeValueAsString(s.groups());
            e.channel = s.channel();
            e.active = s.active();
            e.nextRunAt = s.nextRunAt();
            e.createdBy = s.createdBy();
            e.createdAt = s.createdAt();
            e.updatedAt = s.updatedAt();
            if (novo) {
                em.persist(e);
            }
        });
        return s;
    }

    @Override
    public Optional<Schedule> find(String tenantId, String id) {
        return persistence.inTransaction(em -> Optional.ofNullable(em.find(ScheduleEntity.class, new TenantKey(tenantId, id)))
                .map(JpaScheduleStore::toRecord));
    }

    @Override
    public List<Schedule> list(String tenantId, String dashboardId) {
        return persistence.inTransaction(em -> em.createQuery(
                        "select s from ScheduleEntity s where s.tenantId = :t and s.dashboardId = :d order by s.createdAt, s.id",
                        ScheduleEntity.class)
                .setParameter("t", tenantId).setParameter("d", dashboardId).getResultStream().map(JpaScheduleStore::toRecord).toList());
    }

    @Override
    public int countActive(String tenantId) {
        return persistence.inTransaction(em -> em.createQuery(
                        "select count(s) from ScheduleEntity s where s.tenantId = :t and s.active = true", Long.class)
                .setParameter("t", tenantId).getSingleResult()).intValue();
    }

    @Override
    public boolean delete(String tenantId, String id) {
        return persistence.inTransaction(em -> em.createQuery(
                        "delete from ScheduleEntity s where s.tenantId = :t and s.id = :id")
                .setParameter("t", tenantId).setParameter("id", id).executeUpdate() > 0);
    }

    @Override
    public List<Schedule> due(Instant now, int limit) {
        return persistence.inTransaction(em -> em.createQuery(
                        "select s from ScheduleEntity s where s.active = true and s.nextRunAt <= :now order by s.nextRunAt, s.id",
                        ScheduleEntity.class)
                .setParameter("now", now).setMaxResults(limit).getResultStream().map(JpaScheduleStore::toRecord).toList());
    }

    @Override
    public boolean advance(String tenantId, String id, Instant expected, Instant next) {
        return persistence.inTransaction(em -> em.createQuery(
                        "update ScheduleEntity s set s.nextRunAt = :next where s.tenantId = :t and s.id = :id"
                                + " and s.active = true and s.nextRunAt = :expected")
                .setParameter("next", next).setParameter("t", tenantId).setParameter("id", id)
                .setParameter("expected", expected).executeUpdate() == 1);
    }

    private static Schedule toRecord(ScheduleEntity e) {
        Recurrence r = new Recurrence(Frequency.of(e.frequency).orElseThrow(),
                e.dayOfWeek == null ? null : DayOfWeek.valueOf(e.dayOfWeek.toUpperCase(Locale.ROOT)), e.dayOfMonth,
                LocalTime.parse(e.runTime));
        return new Schedule(e.id, e.tenantId, e.dashboardId, r, ScheduleFormat.of(e.format).orElseThrow(),
                MAPPER.readValue(e.groupsJson, LISTA), e.channel, e.active, e.nextRunAt, e.createdBy, e.createdAt, e.updatedAt);
    }
}
