package tech.integrall.archboard.core.blueprint;

/**
 * Erro da linguagem de expressões (docs/referencia/linguagem-de-expressoes.md, seção 6): de validação, ao salvar, ou
 * de execução. O motivo é o mesmo do interpretador TypeScript.
 */
public final class ErroDeExpressao extends RuntimeException {

    public enum Tipo { VALIDACAO, EXECUCAO }

    private final Tipo tipo;
    private final String motivo;
    private final int posicao;

    public ErroDeExpressao(Tipo tipo, String motivo, int posicao) {
        super(tipo.name().toLowerCase(java.util.Locale.ROOT) + ": " + motivo + " @" + posicao);
        this.tipo = tipo;
        this.motivo = motivo;
        this.posicao = posicao;
    }

    public Tipo tipo() {
        return tipo;
    }

    /** {@code sintaxe}, {@code nome-desconhecido}, {@code tipo}, {@code limite-operacoes}… */
    public String motivo() {
        return motivo;
    }

    /** Posição no texto da expressão, ou -1. */
    public int posicao() {
        return posicao;
    }
}
