package tech.integrall.archboard.core.agenda;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Histórico de envios em memória, para os testes do núcleo. */
public final class InMemoryDeliveryStore implements DeliveryStore {

    private final List<DeliveryRecord> rows = new ArrayList<>();

    @Override
    public synchronized DeliveryRecord append(DeliveryRecord record) {
        rows.add(record);
        return record;
    }

    @Override
    public synchronized List<DeliveryRecord> list(String tenantId, String scheduleId, int limit) {
        return rows.stream().filter(r -> r.tenantId().equals(tenantId) && r.scheduleId().equals(scheduleId))
                .sorted(Comparator.comparing(DeliveryRecord::startedAt).reversed()).limit(limit).toList();
    }

    @Override
    public synchronized List<DeliveryRecord> dueRetries(Instant now, int limit) {
        return rows.stream().filter(r -> r.retryAt() != null && !r.retryAt().isAfter(now))
                .sorted(Comparator.comparing(DeliveryRecord::retryAt)).limit(limit).toList();
    }

    @Override
    public synchronized boolean claimRetry(String tenantId, String id) {
        for (int i = 0; i < rows.size(); i++) {
            DeliveryRecord r = rows.get(i);
            if (r.id().equals(id) && r.tenantId().equals(tenantId) && r.retryAt() != null) {
                rows.set(i, new DeliveryRecord(r.id(), r.tenantId(), r.scheduleId(), r.occurrence(), r.startedAt(),
                        r.finishedAt(), r.releaseId(), r.releaseNumber(), r.groupId(), r.recipients(), r.attempt(), r.status(),
                        r.errorCode(), r.renderKey(), null, r.detailCode()));
                return true;
            }
        }
        return false;
    }

    @Override
    public synchronized int purge(Instant before) {
        int n = rows.size();
        rows.removeIf(r -> r.finishedAt().isBefore(before));
        return n - rows.size();
    }

    public synchronized List<DeliveryRecord> all() {
        return List.copyOf(rows);
    }
}
