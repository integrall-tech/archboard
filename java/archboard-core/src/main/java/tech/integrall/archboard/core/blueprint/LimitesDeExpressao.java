package tech.integrall.archboard.core.blueprint;

/**
 * Limites da avaliação (RFC-005): profundidade da árvore, operações por avaliação e tamanho de lista.
 */
public record LimitesDeExpressao(int profundidade, int operacoes, int lista) {

    public static final LimitesDeExpressao PADRAO = new LimitesDeExpressao(32, 10_000, 1000);
}
