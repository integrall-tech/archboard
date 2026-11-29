package tech.integrall.archboard.core.dados.definicao;

import java.util.Arrays;
import java.util.Optional;

/**
 * Regra de tenant de um dataset (RFC-002, seção 5, invariante 1).
 * <ul>
 *   <li>{@code required}: a definição usa {@code :tenantId}; conferido ao salvar;</li>
 *   <li>{@code none}: sem regra; pode ser salvo, mas painel que o usa não é publicado;</li>
 *   <li>{@code global}: dados comuns a todos os tenants; só em dataset da plataforma.</li>
 * </ul>
 */
public enum TenantRule {
    REQUIRED("required"),
    NONE("none"),
    GLOBAL("global");

    private final String value;

    TenantRule(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static Optional<TenantRule> of(String value) {
        return Arrays.stream(values()).filter(t -> t.value.equals(value)).findFirst();
    }
}
