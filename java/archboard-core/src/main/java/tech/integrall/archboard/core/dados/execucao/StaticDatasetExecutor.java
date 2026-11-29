package tech.integrall.archboard.core.dados.execucao;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinition;
import tech.integrall.archboard.core.escopo.Scope;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Executor de dataset {@code static}: linhas em JSON, leitura direta (RFC-002, seção 3; tarefa 4.4). O
 * dataset fica no tenant que o gravou, e é isso que o isola.
 */
public final class StaticDatasetExecutor implements DatasetExecutor {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    @Override
    public DatasetResult execute(DatasetDefinition def, DatasetQuery query, Scope scope, ScopeBinding binding) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (JsonNode row : def.definition().path("rows")) {
            @SuppressWarnings("unchecked")
            Map<String, Object> values = MAPPER.convertValue(row, LinkedHashMap.class);
            rows.add(values);
        }
        List<FieldInfo> fields = def.output().stream().map(SqlDatasetExecutor::field).toList();
        if (fields.isEmpty() && !rows.isEmpty()) {
            fields = rows.get(0).keySet().stream().map(k -> new FieldInfo(k, null, null)).toList();
        }
        return new DatasetResult(fields, rows, false).limitedTo(query.maxRows());
    }
}
