package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.seguranca.EncryptedSecret;
import tech.integrall.archboard.core.seguranca.SecretCipher;

/** Suíte de contrato do {@link SecretCipher} (RFC-001, seção 3). */
public abstract class SecretCipherContract {

    /** Cifra com chave configurada. */
    protected abstract SecretCipher configuredCipher();

    @Test
    void cifraEDecifra() {
        SecretCipher c = configuredCipher();
        EncryptedSecret s = c.encrypt("t1", "senha-do-erp");

        assertThat(c.available()).isTrue();
        assertThat(s.keyId()).isNotBlank();
        assertThat(s.ciphertext()).doesNotContain("senha-do-erp");
        assertThat(c.decrypt("t1", s)).isEqualTo("senha-do-erp");
    }

    @Test
    void segredoDeUmTenantNaoServeEmOutro() {
        SecretCipher c = configuredCipher();
        EncryptedSecret s = c.encrypt("t1", "senha");

        assertThatThrownBy(() -> c.decrypt("t2", s)).isInstanceOf(RuntimeException.class);
    }

    @Test
    void textoNaoApareceNaRepresentacao() {
        EncryptedSecret s = configuredCipher().encrypt("t1", "senha");

        assertThat(s.toString()).doesNotContain("senha").doesNotContain(s.ciphertext());
    }
}
