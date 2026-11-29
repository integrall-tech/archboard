package tech.integrall.archboard.core.seguranca;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * {@link SecretCipher} padrão: AES-256-GCM do JDK (RFC-005, {@code archboard.secrets.master-key}).
 *
 * <p>Formato da chave mestra: {@code id:base64} com 32 bytes, e várias separadas por vírgula para
 * rotação. A primeira cifra; todas decifram. O tenant entra como dado autenticado: segredo de um tenant
 * não se decifra em outro, mesmo que alguém copie a linha.
 */
public final class AesGcmSecretCipher implements SecretCipher {

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final Map<String, SecretKey> keys;
    private final String currentKeyId;
    private final SecureRandom random = new SecureRandom();

    /**
     * @param masterKey valor de {@code archboard.secrets.master-key}; nulo ou vazio deixa a cifra
     *                  indisponível
     * @throws IllegalStateException chave mal formada; a mensagem nunca traz o valor
     */
    public AesGcmSecretCipher(String masterKey) {
        Map<String, SecretKey> parsed = new LinkedHashMap<>();
        if (masterKey != null && !masterKey.isBlank()) {
            for (String part : masterKey.split(",")) {
                String[] kv = part.trim().split(":", 2);
                if (kv.length != 2 || kv[0].isBlank()) {
                    throw new IllegalStateException("archboard.secrets.master-key: use id:base64, separados por vírgula");
                }
                byte[] bytes;
                try {
                    bytes = Base64.getDecoder().decode(kv[1].trim());
                } catch (IllegalArgumentException e) {
                    throw new IllegalStateException("archboard.secrets.master-key: chave " + kv[0] + " não é Base64");
                }
                if (bytes.length != 32) {
                    throw new IllegalStateException("archboard.secrets.master-key: chave " + kv[0] + " precisa de 32 bytes");
                }
                if (parsed.putIfAbsent(kv[0].trim(), new SecretKeySpec(bytes, "AES")) != null) {
                    throw new IllegalStateException("archboard.secrets.master-key: identificador repetido " + kv[0]);
                }
            }
        }
        this.keys = Map.copyOf(parsed);
        this.currentKeyId = parsed.isEmpty() ? null : parsed.keySet().iterator().next();
    }

    @Override
    public boolean available() {
        return currentKeyId != null;
    }

    @Override
    public EncryptedSecret encrypt(String tenantId, String plainText) {
        if (!available()) {
            throw new SecretUnavailableException(SecretUnavailableException.CIPHER_UNAVAILABLE, Map.of());
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, keys.get(currentKeyId), new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(tenantId.getBytes(StandardCharsets.UTF_8));
            byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            byte[] out = ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array();
            return new EncryptedSecret(currentKeyId, Base64.getEncoder().encodeToString(out));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("falha ao cifrar segredo", e);
        }
    }

    @Override
    public String decrypt(String tenantId, EncryptedSecret secret) {
        SecretKey key = keys.get(secret.keyId());
        if (key == null) {
            throw new SecretUnavailableException(SecretUnavailableException.KEY_UNKNOWN, Map.of("keyId", secret.keyId()));
        }
        try {
            byte[] all = Base64.getDecoder().decode(secret.ciphertext());
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, all, 0, IV_BYTES));
            cipher.updateAAD(tenantId.getBytes(StandardCharsets.UTF_8));
            return new String(cipher.doFinal(all, IV_BYTES, all.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("segredo não decifra com a chave " + secret.keyId() + " neste tenant");
        }
    }
}
