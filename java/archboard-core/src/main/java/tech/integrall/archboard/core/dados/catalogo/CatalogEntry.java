package tech.integrall.archboard.core.dados.catalogo;

import tech.integrall.archboard.core.dados.definicao.DatasetDefinition;

/** Dataset resolvido: a definição e a origem. */
public record CatalogEntry(DatasetDefinition definition, DatasetOrigin origin) {
}
