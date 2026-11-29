package tech.integrall.archboard.archbase;

import br.com.archbase.security.persistence.UserEntity;
import java.util.Map;

/**
 * Atributos de escopo do usuário, como {@code vendedorId} ou {@code carteira} (RFC-002, seção 2.1). O
 * Archbase não os tem: o hospedeiro implementa, lendo do próprio modelo. Vários beans se somam; se dois
 * dão o mesmo atributo, vale o primeiro na ordem do Spring.
 */
@FunctionalInterface
public interface ArchbaseScopeAttributes {

    Map<String, Object> attributes(UserEntity user, String tenantId);
}
