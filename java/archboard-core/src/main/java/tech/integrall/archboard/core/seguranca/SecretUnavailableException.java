package tech.integrall.archboard.core.seguranca;

import java.util.Map;
import tech.integrall.archboard.core.erro.ArchBoardException;

/** Sem chave mestra configurada, ou segredo cifrado com chave que a instalação não tem mais. */
public class SecretUnavailableException extends ArchBoardException {

    public static final String CIPHER_UNAVAILABLE = "secret.cipher-unavailable";
    public static final String KEY_UNKNOWN = "secret.key-unknown";

    public SecretUnavailableException(String code, Map<String, Object> params) {
        super(code, params);
    }
}
