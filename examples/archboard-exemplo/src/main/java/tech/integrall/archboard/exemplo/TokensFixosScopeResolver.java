package tech.integrall.archboard.exemplo;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;
import tech.integrall.archboard.core.agenda.UserScopeResolver;
import tech.integrall.archboard.core.erro.UnauthenticatedException;
import tech.integrall.archboard.core.escopo.RequestContext;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.escopo.ScopeResolver;
import tech.integrall.archboard.core.permissao.Roles;

/**
 * {@code ScopeResolver} de tokens fixos, SÓ PARA O EXEMPLO (tarefa 7.5). Um produto de verdade lê a
 * identidade do próprio mecanismo de autenticação (no Archbase, o módulo archboard-archbase). Nunca vai
 * para o starter.
 *
 * <p>O escopo vem só do token: cabeçalho ou parâmetro com tenant é ignorado.
 *
 * <p>Também é o {@code UserScopeResolver} do envio agendado (ADR-031): o escopo de um usuário sem requisição é o
 * mesmo que ele teria com o próprio token.
 */
@Component
public class TokensFixosScopeResolver implements ScopeResolver, UserScopeResolver {

    /** Papel do hospedeiro que dispensa o filtro de carteira nos datasets do exemplo. */
    public static final String GESTOR = "GESTOR";

    private static final Map<String, Scope> TOKENS = Map.of(
            "aurora-gestor", new Scope("aurora", "gil", Set.of(Roles.DASH_PUBLISHER, Roles.DASH_VIEWER, GESTOR), Map.of()),
            "aurora-ana", new Scope("aurora", "ana", Set.of(Roles.DASH_VIEWER), Map.of("vendedorId", "v1")),
            "aurora-bruno", new Scope("aurora", "bruno", Set.of(Roles.DASH_VIEWER), Map.of("vendedorId", "v2")),
            "aurora-estagiario", new Scope("aurora", "edu", Set.of(Roles.DASH_VIEWER), Map.of()),
            "boreal-gestor", new Scope("boreal", "gina", Set.of(Roles.DASH_PUBLISHER, Roles.DASH_VIEWER, GESTOR), Map.of()),
            "boreal-zeca", new Scope("boreal", "zeca", Set.of(Roles.DASH_VIEWER), Map.of("vendedorId", "v1")));

    @Override
    public Scope resolve(RequestContext request) {
        String auth = request.header("authorization").orElseThrow(UnauthenticatedException::new);
        if (!auth.startsWith("Bearer ")) {
            throw new UnauthenticatedException();
        }
        Scope scope = TOKENS.get(auth.substring("Bearer ".length()).trim());
        if (scope == null) {
            throw new UnauthenticatedException();
        }
        return scope;
    }

    /** Escopo do usuário no tenant, como no token dele; vazio para usuário desconhecido. */
    @Override
    public Optional<Scope> resolve(String tenantId, String userId) {
        return TOKENS.values().stream()
                .filter(s -> s.tenantId().equals(tenantId) && s.userId().equals(userId))
                .findFirst();
    }
}
