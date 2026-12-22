package tech.integrall.archboard.core.agenda;

import java.util.List;
import java.util.Optional;

/**
 * Armazenamento das agendas (ADR-031). A implementação padrão é JPA ({@code archboard-jpa}). Toda leitura é filtrada
 * pelo tenant: agenda de outro tenant se comporta como inexistente.
 */
public interface ScheduleStore {

    /** Grava (cria ou substitui) a agenda. */
    Schedule save(Schedule schedule);

    Optional<Schedule> find(String tenantId, String id);

    /** Agendas de um painel, da mais antiga à mais recente. */
    List<Schedule> list(String tenantId, String dashboardId);

    /** Quantas agendas ativas o tenant tem. */
    int countActive(String tenantId);

    boolean delete(String tenantId, String id);
}
