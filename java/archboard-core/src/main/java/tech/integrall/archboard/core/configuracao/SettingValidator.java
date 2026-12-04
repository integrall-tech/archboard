package tech.integrall.archboard.core.configuracao;

/**
 * Regra de um parâmetro que depende de outros dados do tenant, conferida antes de gravar (por exemplo,
 * {@code assistant.connection} precisa apontar para uma conexão {@code llm} com segredo). Recusa com
 * {@link SettingException}; nada é gravado.
 */
@FunctionalInterface
public interface SettingValidator {

    /**
     * @param value o valor já convertido para o tipo da chave; {@code null} limpa o parâmetro
     */
    void check(String tenantId, SettingKey<?> key, Object value);
}
