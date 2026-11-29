package tech.integrall.archboard.core.dados.execucao;

import tech.integrall.archboard.core.escopo.Scope;

/**
 * Dataset em processo, fornecido pelo hospedeiro como bean (RFC-001, seção 3; ADR-002). O núcleo chama
 * com os parâmetros já validados e o escopo resolvido no servidor; o provider é responsável por filtrar
 * pelo tenant e pelo usuário do escopo.
 */
public interface DatasetProvider {

    /** Chave do dataset, como {@code metas.vendedor}. */
    String key();

    DatasetContract contract();

    DatasetResult execute(DatasetQuery query, Scope scope);
}
