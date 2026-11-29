package tech.integrall.archboard.core.dados.execucao;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinition;
import tech.integrall.archboard.core.escopo.Scope;

/**
 * Executor de dataset {@code provider}: chama o bean {@link DatasetProvider} com a mesma chave, passando o
 * escopo resolvido (spec data-access, "Dataset em processo"; tarefa 4.3). O limite de linhas é aplicado
 * aqui também, seja o que for que o provider devolva.
 */
public final class ProviderDatasetExecutor implements DatasetExecutor {

    private final Map<String, DatasetProvider> providers;

    public ProviderDatasetExecutor(List<DatasetProvider> providers) {
        this.providers = providers.stream().collect(Collectors.toUnmodifiableMap(DatasetProvider::key, Function.identity()));
    }

    @Override
    public DatasetResult execute(DatasetDefinition def, DatasetQuery query, Scope scope, ScopeBinding binding) {
        String key = def.definition().path("provider").asString(def.key());
        DatasetProvider provider = providers.get(key);
        if (provider == null) {
            throw new DataQueryException(DataQueryException.DATASET_NOT_FOUND, Map.of("dataset", key));
        }
        return provider.execute(query, scope).limitedTo(query.maxRows());
    }
}
