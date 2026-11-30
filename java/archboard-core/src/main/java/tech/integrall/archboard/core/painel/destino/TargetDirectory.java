package tech.integrall.archboard.core.painel.destino;

import java.util.List;
import tech.integrall.archboard.core.escopo.Scope;

/**
 * Diretório de destinos de publicação (RFC-001, seção 3; ADR-023): papéis, usuários e slots que o
 * hospedeiro oferece ao diálogo de publicação. Opcional: sem ele, o diálogo aceita valores digitados.
 *
 * <p>Contrato, verificado pela suíte de contrato: nunca devolve {@code null}; respeita o limite; só devolve
 * opções do tipo pedido e do tenant do escopo; aceita busca vazia.
 */
public interface TargetDirectory {

    /**
     * @param query trecho a procurar no valor ou no rótulo; vazio lista as primeiras opções
     * @param limit máximo de opções, maior que zero
     */
    List<TargetOption> search(Scope scope, TargetKind kind, String query, int limit);
}
