package tech.integrall.archboard.exemplo;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import tech.integrall.archboard.core.dados.definicao.OutputField;
import tech.integrall.archboard.core.dados.definicao.ScopeRule;
import tech.integrall.archboard.core.dados.execucao.DatasetContract;
import tech.integrall.archboard.core.dados.execucao.DatasetProvider;
import tech.integrall.archboard.core.dados.execucao.DatasetQuery;
import tech.integrall.archboard.core.dados.execucao.DatasetResult;
import tech.integrall.archboard.core.dados.execucao.FieldInfo;
import tech.integrall.archboard.core.escopo.Scope;
import tools.jackson.databind.json.JsonMapper;

/**
 * Dataset em processo {@code metas.supervisor}, como um adaptador de ERP faria (ADR-007: indicadores de
 * adapters entram como {@code provider}). Lê as metas por tenant e devolve só as do tenant do escopo.
 */
@Component
public class MetasPorSupervisorProvider implements DatasetProvider {

    private final Map<String, List<Map<String, Object>>> porTenant;

    @SuppressWarnings("unchecked")
    public MetasPorSupervisorProvider() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/exemplo/metas.json")) {
            porTenant = JsonMapper.builder().build().readValue(in, Map.class);
        }
    }

    @Override
    public String key() {
        return "metas.supervisor";
    }

    @Override
    public DatasetContract contract() {
        return new DatasetContract("Meta por supervisor", List.of(),
                List.of(new OutputField("supervisor", "string", "dimension", null, null),
                        new OutputField("realizado", "number", "measure", "BRL", "currency"),
                        new OutputField("meta", "number", "measure", "BRL", "currency")),
                ScopeRule.tenantOnly());
    }

    @Override
    public DatasetResult execute(DatasetQuery query, Scope scope) {
        List<FieldInfo> fields = contract().output().stream().map(f -> new FieldInfo(f.field(), f.type(), f.unit())).toList();
        return new DatasetResult(fields, porTenant.getOrDefault(scope.tenantId(), List.of()), false);
    }
}
