package tech.integrall.archboard.core.painel.exibicao;

import tech.integrall.archboard.core.escopo.Scope;

/**
 * Link autenticado pelo token, com o escopo fixo dele: tenant da publicação, usuário sintético
 * {@code display:<id>} sem papéis e os atributos gravados na criação (ADR-024, item 3).
 */
public record DisplaySession(DisplayLink link, Scope scope) {
}
