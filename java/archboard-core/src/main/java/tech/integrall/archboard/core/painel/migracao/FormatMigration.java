package tech.integrall.archboard.core.painel.migracao;

import tools.jackson.databind.node.ObjectNode;

/**
 * Migração pura de formato do painel, de {@code fromVersion()} para {@code fromVersion() + 1}
 * (ADR-012, item 3).
 *
 * <p>Recebe uma cópia do documento e pode alterá-la. Tem de preservar os campos que não conhece:
 * trabalha sobre a árvore JSON, não sobre o modelo tipado, justamente para isso. Migrações são código
 * permanente; não se apaga migração antiga.
 */
public interface FormatMigration {

    int fromVersion();

    ObjectNode migrate(ObjectNode dashboard);
}
