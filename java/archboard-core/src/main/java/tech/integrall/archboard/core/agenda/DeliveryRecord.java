package tech.integrall.archboard.core.agenda;

import java.time.Instant;
import java.util.Objects;

/**
 * Uma linha do histórico de envios (ADR-031, item 9; spec scheduled-delivery, "Histórico sem conteúdo"). Não guarda o
 * arquivo, o escopo, endereços nem a lista de usuários.
 *
 * @param id            identificador
 * @param tenantId      tenant
 * @param scheduleId    agenda
 * @param occurrence    ocorrência prevista
 * @param startedAt     início da tentativa
 * @param finishedAt    fim da tentativa
 * @param releaseId     publicação enviada, ou {@code null} quando não havia
 * @param releaseNumber número da publicação (a versão), ou {@code null}
 * @param groupId       grupo, ou {@code null} quando a ocorrência inteira foi pulada
 * @param recipients    quantos destinatários o desenho tinha
 * @param attempt       tentativa, a partir de 1
 * @param status        resultado
 * @param errorCode     código do erro ou do motivo, ou {@code null}
 * @param renderKey     resumo SHA-256 do escopo do desenho, para a nova tentativa achar o mesmo desenho sem guardar o
 *                      escopo; {@code null} quando não houve desenho
 * @param retryAt       quando tentar de novo; {@code null} sem nova tentativa
 */
public record DeliveryRecord(String id, String tenantId, String scheduleId, Instant occurrence, Instant startedAt,
                             Instant finishedAt, String releaseId, Integer releaseNumber, String groupId, int recipients,
                             int attempt, DeliveryStatus status, String errorCode, String renderKey, Instant retryAt) {

    public DeliveryRecord {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(scheduleId, "scheduleId");
        Objects.requireNonNull(occurrence, "occurrence");
        Objects.requireNonNull(startedAt, "startedAt");
        Objects.requireNonNull(finishedAt, "finishedAt");
        Objects.requireNonNull(status, "status");
    }
}
