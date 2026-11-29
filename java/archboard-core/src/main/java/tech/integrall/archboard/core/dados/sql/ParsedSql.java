package tech.integrall.archboard.core.dados.sql;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Resultado da análise: o texto, a primeira palavra e os parâmetros nomeados na ordem em que aparecem.
 */
public record ParsedSql(String text, SqlDialect dialect, String firstKeyword, List<NamedParameter> parameters) {

    public ParsedSql {
        parameters = List.copyOf(parameters);
    }

    /** Nomes distintos, na ordem da primeira ocorrência. */
    public Set<String> parameterNames() {
        Set<String> names = new LinkedHashSet<>();
        parameters.forEach(p -> names.add(p.name()));
        return names;
    }

    public boolean references(String name) {
        return parameters.stream().anyMatch(p -> p.name().equals(name));
    }
}
