package tech.integrall.archboard.core.painel.armazenamento;

import java.time.Instant;
import java.util.Objects;

/**
 * Versão do histórico de um painel, para consulta e restauração (RFC-004, seção 3).
 *
 * @param id           identificador da versão
 * @param dashboardId  painel
 * @param number       número sequencial no painel, a partir de 1, atribuído pelo armazenamento
 * @param documentJson documento no momento da versão
 * @param label        rótulo opcional dado pelo autor
 * @param createdAt    quando
 * @param createdBy    quem
 */
public record DashboardVersion(String id, String dashboardId, int number, String documentJson, String label,
                               Instant createdAt, String createdBy) {

    public DashboardVersion {
        Objects.requireNonNull(dashboardId, "dashboardId");
        Objects.requireNonNull(documentJson, "documentJson");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(createdBy, "createdBy");
    }
}
