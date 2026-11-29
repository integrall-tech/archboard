package tech.integrall.archboard.core.permissao;

import tech.integrall.archboard.core.escopo.Scope;

/**
 * Decide se um escopo pode executar uma ação sobre um recurso (RFC-001, seção 3). O hospedeiro mapeia
 * os próprios papéis para os do ArchBoard por aqui; a implementação padrão é {@link RolePermissionEvaluator}.
 *
 * <p>O isolamento por tenant não depende desta interface: o núcleo filtra pelo tenant do escopo em
 * toda leitura e gravação, seja qual for a resposta daqui.
 */
public interface PermissionEvaluator {

    boolean can(Scope scope, Action action, ResourceRef resource);
}
