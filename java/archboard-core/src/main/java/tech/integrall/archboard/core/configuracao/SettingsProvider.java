package tech.integrall.archboard.core.configuracao;

import java.util.Map;
import java.util.Optional;
import tech.integrall.archboard.core.escopo.Scope;

/**
 * Parâmetros de tenant (RFC-005, seção 5). A implementação padrão é {@link DefaultSettingsProvider},
 * sobre a tabela {@code tenant_setting}; o hospedeiro pode fornecer a sua, como um plano de controle de
 * tenants (ADR-015, item 4).
 *
 * <p>Seja qual for a implementação, o núcleo, por {@link TenantSettings}, recusa chave desconhecida,
 * valida faixa e limite na gravação e mantém o valor lido dentro do limite da instalação.
 */
public interface SettingsProvider {

    /** Valor resolvido, já com o padrão aplicado. */
    <T> T get(String tenantId, SettingKey<T> key);

    /** Valores resolvidos de todas as chaves de tenant. */
    Map<String, Object> all(String tenantId);

    void set(String tenantId, SettingKey<?> key, Object value, Scope actor);

    /**
     * Valor gravado pelo próprio tenant, sem padrão aplicado, para mostrar a origem na tela de
     * parâmetros. Vazio quando o tenant não alterou a chave ou quando o provider não distingue.
     */
    default Optional<Object> stored(String tenantId, SettingKey<?> key) {
        return Optional.empty();
    }
}
