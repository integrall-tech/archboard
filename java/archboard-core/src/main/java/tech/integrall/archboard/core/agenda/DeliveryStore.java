package tech.integrall.archboard.core.agenda;

import java.time.Instant;
import java.util.List;

/** Histórico de envios (ADR-031, item 9). A implementação padrão é JPA ({@code archboard-jpa}). */
public interface DeliveryStore {

    /** Sem armazenamento: nada é gravado nem lido, e a agenda fica indisponível. */
    DeliveryStore UNAVAILABLE = new DeliveryStore() {
        @Override
        public DeliveryRecord append(DeliveryRecord record) {
            throw new ScheduleException(ScheduleException.UNAVAILABLE, java.util.Map.of());
        }

        @Override
        public List<DeliveryRecord> list(String tenantId, String scheduleId, int limit) {
            throw new ScheduleException(ScheduleException.UNAVAILABLE, java.util.Map.of());
        }

        @Override
        public List<DeliveryRecord> dueRetries(Instant now, int limit) {
            return List.of();
        }

        @Override
        public boolean claimRetry(String tenantId, String id) {
            return false;
        }

        @Override
        public int purge(Instant before) {
            return 0;
        }
    };

    DeliveryRecord append(DeliveryRecord record);

    /** Histórico de uma agenda, do mais recente ao mais antigo. */
    List<DeliveryRecord> list(String tenantId, String scheduleId, int limit);

    /** Tentativas que falharam e esperam nova tentativa ({@code retryAt <= now}), de todos os tenants. */
    List<DeliveryRecord> dueRetries(Instant now, int limit);

    /**
     * Reserva a nova tentativa: limpa {@code retryAt} da linha numa atualização condicional. Só uma instância
     * consegue.
     */
    boolean claimRetry(String tenantId, String id);

    /** Apaga as linhas que terminaram antes de {@code before}; devolve quantas. */
    int purge(Instant before);
}
