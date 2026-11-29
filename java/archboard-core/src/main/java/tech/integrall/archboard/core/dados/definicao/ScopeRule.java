package tech.integrall.archboard.core.dados.definicao;

import java.util.Set;

/**
 * Escopo do dataset (RFC-002, seções 2 e 2.1 / 5.1).
 *
 * @param tenant      regra de tenant
 * @param byAttribute se as linhas são filtradas por um atributo do escopo do usuário
 * @param attribute   nome do atributo ({@code vendedorId}), quando {@code byAttribute}
 * @param bypassRoles papéis que dispensam o atributo; para eles o parâmetro é ligado como nulo
 */
public record ScopeRule(TenantRule tenant, boolean byAttribute, String attribute, Set<String> bypassRoles) {

    public ScopeRule {
        bypassRoles = bypassRoles == null ? Set.of() : Set.copyOf(bypassRoles);
    }

    public static ScopeRule tenantOnly() {
        return new ScopeRule(TenantRule.REQUIRED, false, null, Set.of());
    }
}
