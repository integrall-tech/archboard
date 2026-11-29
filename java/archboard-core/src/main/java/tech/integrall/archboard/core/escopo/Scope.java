package tech.integrall.archboard.core.escopo;

import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Escopo da requisição, resolvido no servidor pelo {@link ScopeResolver} (RFC-001, seção 3). O cliente
 * nunca o informa (constituição, invariante de segurança 2).
 *
 * @param tenantId   tenant da requisição; toda leitura e gravação é filtrada por ele
 * @param userId     usuário autenticado
 * @param roles      papéis do ArchBoard, já mapeados pelo hospedeiro (ex.: {@code DASH_AUTHOR})
 * @param attributes atributos de escopo usados pelos datasets (ex.: {@code vendedorId}, {@code carteira})
 */
public record Scope(String tenantId, String userId, Set<String> roles, Map<String, Object> attributes) {

    public Scope {
        tenantId = requireText(tenantId, "tenantId");
        userId = requireText(userId, "userId");
        roles = roles == null ? Set.of() : Set.copyOf(roles);
        attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
    }

    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    private static String requireText(String value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " vazio");
        }
        return value;
    }
}
