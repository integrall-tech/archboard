package tech.integrall.archboard.jpa;

import java.time.Instant;
import java.util.List;
import tech.integrall.archboard.core.agenda.DeliveryRecord;
import tech.integrall.archboard.core.agenda.DeliveryStatus;
import tech.integrall.archboard.core.agenda.DeliveryStore;
import tech.integrall.archboard.jpa.entidade.DeliveryEntity;

/** {@link DeliveryStore} padrão, na tabela {@code dashboard_delivery} (ADR-031). */
public final class JpaDeliveryStore implements DeliveryStore {

    private final ArchBoardPersistence persistence;

    public JpaDeliveryStore(ArchBoardPersistence persistence) {
        this.persistence = persistence;
    }

    @Override
    public DeliveryRecord append(DeliveryRecord r) {
        persistence.runInTransaction(em -> {
            DeliveryEntity e = new DeliveryEntity();
            e.tenantId = r.tenantId();
            e.id = r.id();
            e.scheduleId = r.scheduleId();
            e.occurrence = r.occurrence();
            e.startedAt = r.startedAt();
            e.finishedAt = r.finishedAt();
            e.releaseId = r.releaseId();
            e.releaseNumber = r.releaseNumber();
            e.groupId = r.groupId();
            e.recipients = r.recipients();
            e.attempt = r.attempt();
            e.status = r.status().value();
            e.errorCode = r.errorCode();
            e.renderKey = r.renderKey();
            e.retryAt = r.retryAt();
            e.detailCode = r.detailCode();
            em.persist(e);
        });
        return r;
    }

    @Override
    public List<DeliveryRecord> list(String tenantId, String scheduleId, int limit) {
        return persistence.inTransaction(em -> em.createQuery(
                        "select d from DeliveryEntity d where d.tenantId = :t and d.scheduleId = :s"
                                + " order by d.startedAt desc, d.attempt desc", DeliveryEntity.class)
                .setParameter("t", tenantId).setParameter("s", scheduleId).setMaxResults(limit)
                .getResultStream().map(JpaDeliveryStore::toRecord).toList());
    }

    @Override
    public List<DeliveryRecord> dueRetries(Instant now, int limit) {
        return persistence.inTransaction(em -> em.createQuery(
                        "select d from DeliveryEntity d where d.retryAt is not null and d.retryAt <= :now order by d.retryAt, d.id",
                        DeliveryEntity.class)
                .setParameter("now", now).setMaxResults(limit).getResultStream().map(JpaDeliveryStore::toRecord).toList());
    }

    @Override
    public boolean claimRetry(String tenantId, String id) {
        return persistence.inTransaction(em -> em.createQuery(
                        "update DeliveryEntity d set d.retryAt = null where d.tenantId = :t and d.id = :id and d.retryAt is not null")
                .setParameter("t", tenantId).setParameter("id", id).executeUpdate() == 1);
    }

    @Override
    public int purge(Instant before) {
        return persistence.inTransaction(em -> em.createQuery("delete from DeliveryEntity d where d.finishedAt < :b")
                .setParameter("b", before).executeUpdate());
    }

    private static DeliveryRecord toRecord(DeliveryEntity e) {
        return new DeliveryRecord(e.id, e.tenantId, e.scheduleId, e.occurrence, e.startedAt, e.finishedAt, e.releaseId,
                e.releaseNumber, e.groupId, e.recipients, e.attempt, DeliveryStatus.of(e.status), e.errorCode, e.renderKey,
                e.retryAt, e.detailCode);
    }
}
