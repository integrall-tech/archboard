package tech.integrall.archboard.core.escopo;

/**
 * Resolve tenant, usuário, papéis e atributos de uma requisição (RFC-001, seção 3).
 *
 * <p>Não tem implementação padrão no modo embarcado: sem ela, a aplicação não sobe. Isso evita que um
 * produto rode sem escopo por descuido. Quando não for possível resolver, a implementação lança
 * {@link tech.integrall.archboard.core.erro.UnauthenticatedException}; nunca devolve um escopo padrão.
 */
public interface ScopeResolver {

    Scope resolve(RequestContext request);
}
