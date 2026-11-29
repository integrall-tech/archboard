package tech.integrall.archboard.core.configuracao;

import java.util.Map;
import tech.integrall.archboard.core.erro.ArchBoardException;

/**
 * Parâmetro recusado (RFC-005, seção 7): chave desconhecida, valor inválido, fora da faixa ou do limite
 * da instalação. Responde 400; a chave e o limite vão como extensões do {@code problem+json}.
 */
public class SettingException extends ArchBoardException {

    public static final String UNKNOWN_KEY = "setting.unknown-key";
    public static final String INVALID_VALUE = "setting.invalid-value";
    public static final String BELOW_MINIMUM = "setting.below-minimum";
    public static final String NOT_ALLOWED = "setting.not-allowed";
    public static final String ABOVE_CEILING = "setting.above-ceiling";
    public static final String BELOW_FLOOR = "setting.below-floor";
    public static final String NOT_TENANT_LEVEL = "setting.not-tenant-level";

    public SettingException(String code, Map<String, Object> params) {
        super(code, params);
    }

    static SettingException unknown(String key) {
        return new SettingException(UNKNOWN_KEY, Map.of("key", key));
    }

    static SettingException invalid(SettingKey<?> key) {
        return new SettingException(INVALID_VALUE, Map.of("key", key.key(), "type", key.type().name()));
    }
}
