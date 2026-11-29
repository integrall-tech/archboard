package tech.integrall.archboard.core.seguranca;

/**
 * Segredo cifrado (RFC-001, seção 3): o identificador da chave que cifrou e o texto cifrado em Base64.
 * Nunca volta em resposta de API, pacote ou log (constituição, invariante de segurança 4).
 */
public record EncryptedSecret(String keyId, String ciphertext) {

    @Override
    public String toString() {
        return "EncryptedSecret[keyId=" + keyId + "]";
    }
}
