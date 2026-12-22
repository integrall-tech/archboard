package tech.integrall.archboard.core.agenda;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Agenda de envio de um painel (ADR-031, item 1). Envia a publicação vigente do painel em cada ocorrência.
 *
 * @param id          identificador
 * @param tenantId    tenant
 * @param dashboardId painel
 * @param recurrence  quando envia, no fuso {@code schedule.timezone} do tenant
 * @param format      formato do arquivo
 * @param groups      identificadores dos grupos do {@link RecipientDirectory}
 * @param channel     chave do {@link DeliveryChannel}
 * @param active      ativa ou pausada
 * @param nextRunAt   próxima ocorrência; {@code null} quando pausada
 * @param createdBy   quem criou
 * @param createdAt   quando criou
 * @param updatedAt   última alteração
 */
public record Schedule(String id, String tenantId, String dashboardId, Recurrence recurrence, ScheduleFormat format,
                       List<String> groups, String channel, boolean active, Instant nextRunAt, String createdBy,
                       Instant createdAt, Instant updatedAt) {

    public Schedule {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(dashboardId, "dashboardId");
        Objects.requireNonNull(recurrence, "recurrence");
        Objects.requireNonNull(format, "format");
        groups = List.copyOf(groups);
        Objects.requireNonNull(channel, "channel");
    }
}
