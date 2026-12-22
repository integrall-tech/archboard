package tech.integrall.archboard.core.agenda;

import java.util.List;
import java.util.Optional;

/**
 * Armazenamento das agendas (ADR-031). A implementação padrão é JPA ({@code archboard-jpa}). Toda leitura é filtrada
 * pelo tenant: agenda de outro tenant se comporta como inexistente.
 */
public interface ScheduleStore {

    /** Sem armazenamento (hospedeiro com as próprias lojas e sem esta): a agenda fica indisponível. */
    ScheduleStore UNAVAILABLE = new ScheduleStore() {
        private ScheduleException off() {
            return new ScheduleException(ScheduleException.UNAVAILABLE, java.util.Map.of());
        }

        @Override
        public Schedule save(Schedule schedule) {
            throw off();
        }

        @Override
        public Optional<Schedule> find(String tenantId, String id) {
            throw off();
        }

        @Override
        public List<Schedule> list(String tenantId, String dashboardId) {
            throw off();
        }

        @Override
        public int countActive(String tenantId) {
            throw off();
        }

        @Override
        public boolean delete(String tenantId, String id) {
            throw off();
        }

        @Override
        public List<Schedule> due(java.time.Instant now, int limit) {
            return List.of();
        }

        @Override
        public boolean advance(String tenantId, String id, java.time.Instant expected, java.time.Instant next) {
            return false;
        }
    };

    /** Grava (cria ou substitui) a agenda. */
    Schedule save(Schedule schedule);

    Optional<Schedule> find(String tenantId, String id);

    /** Agendas de um painel, da mais antiga à mais recente. */
    List<Schedule> list(String tenantId, String dashboardId);

    /** Quantas agendas ativas o tenant tem. */
    int countActive(String tenantId);

    boolean delete(String tenantId, String id);

    /** Agendas ativas de todos os tenants com a ocorrência vencida ({@code nextRunAt <= now}), da mais antiga. */
    List<Schedule> due(java.time.Instant now, int limit);

    /**
     * Reserva a ocorrência (spec scheduled-delivery, "Uma execução por ocorrência"): troca {@code nextRunAt} de
     * {@code expected} para {@code next} numa atualização condicional. Só uma instância consegue; as demais recebem
     * {@code false} e não enviam.
     */
    boolean advance(String tenantId, String id, java.time.Instant expected, java.time.Instant next);
}
