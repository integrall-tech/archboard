package tech.integrall.archboard.core.dados.definicao;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Parâmetro declarado pelo dataset.
 *
 * @param options valores aceitos, só para {@code string} e {@code stringList}; vazia aceita qualquer valor do
 *                tipo (spec data-access, "Opções de parâmetro")
 */
public record ParamSpec(String name, ParamType type, boolean required, List<ParamOption> options) {

    public ParamSpec {
        options = options == null ? List.of() : List.copyOf(options);
        if (!options.isEmpty() && !acceptsOptions(type)) {
            throw new IllegalArgumentException("options not allowed for type " + type);
        }
        Set<String> seen = new HashSet<>();
        for (ParamOption o : options) {
            if (!seen.add(o.value())) {
                throw new IllegalArgumentException("duplicate option " + o.value());
            }
        }
    }

    public ParamSpec(String name, ParamType type, boolean required) {
        this(name, type, required, List.of());
    }

    /** Se o tipo aceita lista de opções. */
    public static boolean acceptsOptions(ParamType type) {
        return type == ParamType.STRING || type == ParamType.STRING_LIST;
    }

    /** Se o valor está entre as opções; sem opções, todo valor vale. */
    public boolean allows(String value) {
        return options.isEmpty() || options.stream().anyMatch(o -> o.value().equals(value));
    }
}
