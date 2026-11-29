package tech.integrall.archboard.archbase;

import br.com.archbase.security.persistence.UserEntity;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import tech.integrall.archboard.core.escopo.RequestContext;

/** Usuários Archbase de teste e a autenticação que o Spring Security daria a eles. */
final class Usuarios {

    private Usuarios() {
    }

    static UserEntity usuario(String id, String tenant, String nome) {
        UserEntity u = new UserEntity();
        u.setId(id);
        u.setTenantId(tenant);
        u.setUserName(nome);
        u.setEmail(nome + "@exemplo.com");
        return u;
    }

    static Authentication autenticado(UserEntity u) {
        return UsernamePasswordAuthenticationToken.authenticated(u, null, List.of());
    }

    /** Requisição que carrega, num cabeçalho de teste, qual usuário o Spring Security autenticou. */
    static RequestContext requisicao(String usuarioDeTeste, Map<String, List<String>> extras) {
        Map<String, List<String>> headers = new java.util.LinkedHashMap<>(extras);
        if (usuarioDeTeste != null) {
            headers.put("x-teste-autenticado", List.of(usuarioDeTeste));
        }
        return new RequestContext("GET", "/api/archboard/v1/dashboards", headers, null);
    }

    static Optional<Authentication> pelaRequisicao(RequestContext r, Map<String, UserEntity> usuarios) {
        return r.header("x-teste-autenticado").map(usuarios::get).map(Usuarios::autenticado);
    }
}
