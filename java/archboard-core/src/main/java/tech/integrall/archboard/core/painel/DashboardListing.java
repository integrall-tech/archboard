package tech.integrall.archboard.core.painel;

import java.util.List;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;
import tech.integrall.archboard.core.painel.armazenamento.ReleaseTarget;

/**
 * Item da lista de painéis (ADR-023): o rascunho, o modo de layout do documento e os destinos da
 * publicação ativa (vazio se nunca publicado).
 */
public record DashboardListing(DashboardDraft draft, String layoutMode, List<ReleaseTarget> targets) {

    public DashboardListing {
        targets = List.copyOf(targets);
    }
}
