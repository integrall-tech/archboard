package tech.integrall.archboard.core.dados.definicao;

import java.util.List;
import java.util.Optional;
import tools.jackson.databind.JsonNode;

/**
 * Definição de dataset, já lida e validada (RFC-002, seção 2).
 *
 * @param key             chave estável, como {@code vendas.por-vendedor}
 * @param name            nome para o catálogo
 * @param type            tipo
 * @param connection      chave da conexão, em dataset {@code sql}
 * @param scope           regra de escopo
 * @param params          parâmetros aceitos na chamada de dados
 * @param definition      corpo do tipo: {@code sql}, {@code rows} ou {@code provider}
 * @param output          campos de saída declarados
 * @param cacheTtlSeconds TTL do cache; nulo usa {@code data.default-cache-ttl} do tenant
 * @param maxRows         limite de linhas do dataset; o efetivo é o menor entre este e o do tenant
 * @param timeoutSeconds  limite de tempo do dataset; idem
 * @param document        o JSON original, para gravar como veio
 */
public record DatasetDefinition(String key, String name, DatasetType type, String connection, ScopeRule scope,
                                List<ParamSpec> params, JsonNode definition, List<OutputField> output,
                                Integer cacheTtlSeconds, Integer maxRows, Integer timeoutSeconds, JsonNode document) {

    public DatasetDefinition {
        params = List.copyOf(params);
        output = List.copyOf(output);
    }

    public Optional<ParamSpec> param(String name) {
        return params.stream().filter(p -> p.name().equals(name)).findFirst();
    }

    /** Texto SQL de dataset {@code sql}. */
    public String sql() {
        return definition.path("sql").asString();
    }
}
