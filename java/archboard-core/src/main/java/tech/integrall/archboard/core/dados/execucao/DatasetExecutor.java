package tech.integrall.archboard.core.dados.execucao;

import tech.integrall.archboard.core.dados.definicao.DatasetDefinition;
import tech.integrall.archboard.core.escopo.Scope;

/** Executa um tipo de dataset. Recebe tudo já validado; devolve até {@code maxRows + 1} linhas ou mais. */
public interface DatasetExecutor {

    DatasetResult execute(DatasetDefinition definition, DatasetQuery query, Scope scope, ScopeBinding binding);
}
