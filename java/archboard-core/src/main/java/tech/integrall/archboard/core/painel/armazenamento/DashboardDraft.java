package tech.integrall.archboard.core.painel.armazenamento;

import java.time.Instant;
import java.util.Objects;

/**
 * Rascunho de um painel, o registro que os autores editam (RFC-004, seção 3).
 *
 * @param id              identificador do painel
 * @param name            nome, repetido do documento para listagem
 * @param documentJson    documento do painel na versão atual do formato, com campos desconhecidos
 * @param createdAt       criação
 * @param createdBy       quem criou
 * @param updatedAt       última gravação
 * @param updatedBy       quem gravou por último
 * @param activeReleaseId publicação ativa, ou {@code null} se nunca publicado
 */
public record DashboardDraft(String id, String name, String documentJson, Instant createdAt, String createdBy,
                             Instant updatedAt, String updatedBy, String activeReleaseId) {

    public DashboardDraft {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(documentJson, "documentJson");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(createdBy, "createdBy");
        Objects.requireNonNull(updatedAt, "updatedAt");
        Objects.requireNonNull(updatedBy, "updatedBy");
    }

    /**
     * Revisão do rascunho para gravação otimista (ADR-023): o instante da última gravação, em
     * microssegundos, a precisão do PostgreSQL. Opaca para o cliente.
     */
    public String revision() {
        return revisionOf(updatedAt);
    }

    public static String revisionOf(Instant at) {
        return Long.toString(at.getEpochSecond() * 1_000_000L + at.getNano() / 1_000L, 36);
    }

    public DashboardDraft withContent(String newName, String newDocumentJson, Instant at, String by) {
        return new DashboardDraft(id, newName, newDocumentJson, createdAt, createdBy, at, by, activeReleaseId);
    }
}
