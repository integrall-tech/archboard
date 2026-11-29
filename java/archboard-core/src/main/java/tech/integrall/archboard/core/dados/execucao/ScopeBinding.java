package tech.integrall.archboard.core.dados.execucao;

/**
 * Valores de escopo que o núcleo injeta numa execução (RFC-002, seções 2.1 e 4).
 *
 * @param tenantId       {@code :tenantId}
 * @param userId         {@code :userId}
 * @param attribute      nome do atributo de escopo do dataset, ou {@code null}
 * @param attributeValue valor de {@code :scope.<atributo>}; {@code null} quando o papel dispensa
 * @param bypassed       se o valor é nulo por papel de {@code bypassRoles}
 */
public record ScopeBinding(String tenantId, String userId, String attribute, Object attributeValue, boolean bypassed) {
}
