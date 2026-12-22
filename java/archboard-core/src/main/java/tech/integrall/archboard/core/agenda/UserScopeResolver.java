package tech.integrall.archboard.core.agenda;

import java.util.Optional;
import tech.integrall.archboard.core.escopo.Scope;

/**
 * Escopo de um usuário sem requisição, para o envio agendado (ADR-031, item 2). O hospedeiro aplica as mesmas
 * regras do {@link tech.integrall.archboard.core.escopo.ScopeResolver}: papéis e atributos que a pessoa teria ao
 * abrir o painel.
 */
public interface UserScopeResolver {

    /**
     * @return o escopo do usuário no tenant; vazio quando o usuário é desconhecido ou está inativo, e então ele não
     *         recebe o envio
     */
    Optional<Scope> resolve(String tenantId, String userId);
}
