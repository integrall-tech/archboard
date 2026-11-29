package tech.integrall.archboard.starter;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import tech.integrall.archboard.core.erro.UnauthenticatedException;
import tech.integrall.archboard.core.escopo.RequestContext;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.escopo.ScopeResolver;

/** {@link ScopeResolver} de teste: lê o escopo de cabeçalhos. Só em teste; nunca no starter. */
final class CabecalhosDeTeste implements ScopeResolver {

    @Override
    public Scope resolve(RequestContext request) {
        String tenant = request.header("x-teste-tenant").orElseThrow(UnauthenticatedException::new);
        String user = request.header("x-teste-usuario").orElseThrow(UnauthenticatedException::new);
        Set<String> roles = Arrays.stream(request.header("x-teste-papeis").orElse("").split(","))
                .filter(s -> !s.isBlank()).collect(Collectors.toSet());
        return new Scope(tenant, user, roles, Map.of());
    }
}
