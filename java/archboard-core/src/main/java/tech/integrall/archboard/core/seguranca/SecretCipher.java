package tech.integrall.archboard.core.seguranca;

/**
 * Cifra dos segredos de conexão (RFC-001, seção 3; RFC-005). O padrão é {@link AesGcmSecretCipher}; o
 * hospedeiro pode trocar por um cofre próprio.
 */
public interface SecretCipher {

    EncryptedSecret encrypt(String tenantId, String plainText);

    String decrypt(String tenantId, EncryptedSecret secret);

    /** Falso sem chave configurada: criar conexão com segredo é recusado. */
    boolean available();
}
