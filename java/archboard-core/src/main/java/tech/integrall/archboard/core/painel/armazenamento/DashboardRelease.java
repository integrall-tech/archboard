package tech.integrall.archboard.core.painel.armazenamento;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Publicação de um painel: cópia imutável do documento e da lista de datasets no momento da
 * publicação (dashboard-model, requisito "Rascunho, versão e publicação separados"; RFC-004, seção 3).
 * Qual publicação está no ar é dado pelo painel ({@link DashboardDraft#activeReleaseId()}), para que
 * reverter não precise alterar nenhuma publicação.
 *
 * @param id           identificador da publicação
 * @param dashboardId  painel
 * @param number       número sequencial no painel, a partir de 1, atribuído pelo armazenamento
 * @param documentJson documento publicado
 * @param datasets     chaves dos datasets que o documento usa, em ordem
 * @param targets      destinatários
 * @param publishedAt  quando
 * @param publishedBy  quem
 */
public record DashboardRelease(String id, String dashboardId, int number, String documentJson, List<String> datasets,
                               List<ReleaseTarget> targets, Instant publishedAt, String publishedBy) {

    public DashboardRelease {
        Objects.requireNonNull(dashboardId, "dashboardId");
        Objects.requireNonNull(documentJson, "documentJson");
        Objects.requireNonNull(publishedAt, "publishedAt");
        Objects.requireNonNull(publishedBy, "publishedBy");
        datasets = datasets == null ? List.of() : List.copyOf(datasets);
        targets = targets == null ? List.of() : List.copyOf(targets);
    }
}
