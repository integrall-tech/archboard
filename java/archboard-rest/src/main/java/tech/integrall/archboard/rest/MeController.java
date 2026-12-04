package tech.integrall.archboard.rest;

import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.permissao.Roles;

/**
 * O escopo de quem chama, como o servidor o resolveu (ADR-027, item 6: "Usuários e papéis", só leitura). Os usuários
 * são do provedor de identidade ou do hospedeiro; o ArchBoard não os cadastra. Devolve só o escopo do próprio usuário.
 */
@ArchBoardApi
@RestController
public class MeController {

    /**
     * @param unrecognizedRoles papéis do token que o ArchBoard não usa (do hospedeiro ou do provedor)
     */
    public record MeView(String tenantId, String userId, List<String> roles, List<String> unrecognizedRoles,
                         Map<String, Object> attributes, List<String> recognizedRoles) {
    }

    @GetMapping("/me")
    public ResponseEntity<MeView> me(Scope scope) {
        List<String> conhecidos = Roles.ALL.stream().filter(scope::hasRole).toList();
        List<String> outros = List.copyOf(new TreeSet<>(scope.roles().stream().filter(r -> !Roles.ALL.contains(r)).toList()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new MeView(scope.tenantId(), scope.userId(), conhecidos, outros, scope.attributes(), Roles.ALL));
    }
}
