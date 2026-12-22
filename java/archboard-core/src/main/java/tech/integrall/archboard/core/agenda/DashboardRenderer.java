package tech.integrall.archboard.core.agenda;

/**
 * Desenho de uma publicação no servidor (ADR-031, item 4). A implementação padrão fica no módulo
 * {@code archboard-render}; o hospedeiro pode fornecer outra.
 */
public interface DashboardRenderer {

    /**
     * @throws RenderException com o código da falha, que vai para o histórico
     */
    RenderedFile render(RenderRequest request);
}
