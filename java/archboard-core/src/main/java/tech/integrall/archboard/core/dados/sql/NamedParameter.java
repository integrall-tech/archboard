package tech.integrall.archboard.core.dados.sql;

/**
 * Ocorrência de parâmetro nomeado no texto: {@code :filial}, {@code :periodo.inicio},
 * {@code :scope.vendedorId}.
 *
 * @param name  nome completo, sem os dois-pontos
 * @param start posição do {@code :} no texto
 * @param end   posição logo depois do nome
 */
public record NamedParameter(String name, int start, int end) {

    /** Primeiro segmento: {@code periodo} em {@code periodo.inicio}. */
    public String root() {
        int dot = name.indexOf('.');
        return dot < 0 ? name : name.substring(0, dot);
    }
}
