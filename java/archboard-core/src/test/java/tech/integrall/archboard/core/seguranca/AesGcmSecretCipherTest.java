package tech.integrall.archboard.core.seguranca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;
import org.junit.jupiter.api.Test;

/** Tarefa 4.11; spec data-access, "Segredos de conexão cifrados". */
class AesGcmSecretCipherTest {

    private static String chave(int semente) {
        byte[] b = new byte[32];
        for (int i = 0; i < b.length; i++) {
            b[i] = (byte) (i * 7 + semente);
        }
        return Base64.getEncoder().encodeToString(b);
    }

    @Test
    void cifraEDecifraNoMesmoTenant() {
        SecretCipher c = new AesGcmSecretCipher("k1:" + chave(1));
        EncryptedSecret s = c.encrypt("t1", "senha-do-erp");

        assertThat(s.keyId()).isEqualTo("k1");
        assertThat(s.ciphertext()).doesNotContain("senha-do-erp");
        assertThat(c.decrypt("t1", s)).isEqualTo("senha-do-erp");
        assertThat(s.toString()).doesNotContain(s.ciphertext());
    }

    @Test
    void cifraDuasVezesDaTextosDiferentes() {
        SecretCipher c = new AesGcmSecretCipher("k1:" + chave(1));
        assertThat(c.encrypt("t1", "x").ciphertext()).isNotEqualTo(c.encrypt("t1", "x").ciphertext());
    }

    @Test
    void segredoDeUmTenantNaoDecifraEmOutro() {
        SecretCipher c = new AesGcmSecretCipher("k1:" + chave(1));
        EncryptedSecret s = c.encrypt("t1", "senha");

        assertThatThrownBy(() -> c.decrypt("t2", s)).isInstanceOf(IllegalStateException.class);
    }

    // Cenário: Rotação de chave.
    @Test
    void rotacaoChaveNovaCifraEAnteriorAindaDecifra() {
        EncryptedSecret antigo = new AesGcmSecretCipher("k1:" + chave(1)).encrypt("t1", "senha-antiga");
        SecretCipher rotacionado = new AesGcmSecretCipher("k2:" + chave(2) + ",k1:" + chave(1));

        assertThat(rotacionado.decrypt("t1", antigo)).isEqualTo("senha-antiga");
        assertThat(rotacionado.encrypt("t1", "nova").keyId()).isEqualTo("k2");
    }

    // Cenário: Sem chave configurada.
    @Test
    void semChaveFicaIndisponivelERecusaCifrar() {
        SecretCipher c = new AesGcmSecretCipher(null);

        assertThat(c.available()).isFalse();
        assertThatThrownBy(() -> c.encrypt("t1", "x")).isInstanceOfSatisfying(SecretUnavailableException.class,
                e -> assertThat(e.code()).isEqualTo(SecretUnavailableException.CIPHER_UNAVAILABLE));
    }

    @Test
    void chaveMalFormadaNaoMostraOValor() {
        assertThatThrownBy(() -> new AesGcmSecretCipher("k1:curta"))
                .isInstanceOf(IllegalStateException.class).hasMessageNotContaining("curta");
        assertThatThrownBy(() -> new AesGcmSecretCipher("sem-identificador"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void chaveRemovidaDaInstalacaoEAvisada() {
        EncryptedSecret s = new AesGcmSecretCipher("k1:" + chave(1)).encrypt("t1", "x");
        SecretCipher outra = new AesGcmSecretCipher("k9:" + chave(9));

        assertThatThrownBy(() -> outra.decrypt("t1", s)).isInstanceOfSatisfying(SecretUnavailableException.class,
                e -> assertThat(e.code()).isEqualTo(SecretUnavailableException.KEY_UNKNOWN));
    }
}
