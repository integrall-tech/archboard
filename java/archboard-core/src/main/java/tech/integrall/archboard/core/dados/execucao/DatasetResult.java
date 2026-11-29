package tech.integrall.archboard.core.dados.execucao;

import java.util.List;
import java.util.Map;

/**
 * Resultado de um dataset.
 *
 * @param fields    campos, na ordem
 * @param rows      linhas, campo para valor
 * @param truncated se havia mais linhas que o limite efetivo
 */
public record DatasetResult(List<FieldInfo> fields, List<Map<String, Object>> rows, boolean truncated) {

    public DatasetResult {
        fields = List.copyOf(fields);
        rows = List.copyOf(rows);
    }

    /** No máximo {@code maxRows} linhas, marcando {@code truncated} quando corta. */
    public DatasetResult limitedTo(int maxRows) {
        if (rows.size() <= maxRows) {
            return this;
        }
        return new DatasetResult(fields, rows.subList(0, maxRows), true);
    }
}
