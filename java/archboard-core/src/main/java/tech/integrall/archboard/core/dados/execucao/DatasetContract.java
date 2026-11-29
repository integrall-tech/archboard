package tech.integrall.archboard.core.dados.execucao;

import java.util.List;
import tech.integrall.archboard.core.dados.definicao.OutputField;
import tech.integrall.archboard.core.dados.definicao.ParamSpec;
import tech.integrall.archboard.core.dados.definicao.ScopeRule;

/**
 * Contrato de um {@link DatasetProvider}: o que aparece no catálogo (spec data-access, "Dataset em
 * processo").
 *
 * @param name   nome para o catálogo
 * @param params parâmetros aceitos
 * @param output campos de saída
 * @param scope  regra de escopo; {@code required} diz que o provider filtra pelo tenant do escopo recebido
 */
public record DatasetContract(String name, List<ParamSpec> params, List<OutputField> output, ScopeRule scope) {

    public DatasetContract {
        params = List.copyOf(params);
        output = List.copyOf(output);
    }
}
