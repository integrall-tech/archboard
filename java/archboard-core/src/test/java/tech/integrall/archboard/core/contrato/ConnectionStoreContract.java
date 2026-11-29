package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.dados.conexao.ConnectionStore;
import tech.integrall.archboard.core.dados.conexao.StoredConnection;
import tech.integrall.archboard.core.seguranca.EncryptedSecret;

/** Suíte de contrato do {@link ConnectionStore}: segredo guardado como veio, cifrado. */
public abstract class ConnectionStoreContract {

    protected abstract ConnectionStore emptyStore();

    private static final Instant T = Instant.parse("2026-11-29T12:00:00Z").truncatedTo(ChronoUnit.MILLIS);

    @Test
    void gravaELeComOSegredoCifrado() {
        ConnectionStore s = emptyStore();
        s.save("t1", new StoredConnection("erp", "jdbc:postgresql://h/db", "leitor", new EncryptedSecret("k1", "AAAA"), T, "u"));

        assertThat(s.find("t1", "erp")).hasValueSatisfying(c -> {
            assertThat(c.jdbcUrl()).isEqualTo("jdbc:postgresql://h/db");
            assertThat(c.secret()).isEqualTo(new EncryptedSecret("k1", "AAAA"));
            assertThat(c.updatedAt()).isEqualTo(T);
        });
    }

    @Test
    void semSegredoERegravacao() {
        ConnectionStore s = emptyStore();
        s.save("t1", new StoredConnection("erp", "jdbc:a", "u", null, T, "u"));
        s.save("t1", new StoredConnection("erp", "jdbc:b", "u", null, T, "u"));

        assertThat(s.list("t1")).singleElement().satisfies(c -> {
            assertThat(c.jdbcUrl()).isEqualTo("jdbc:b");
            assertThat(c.secret()).isNull();
        });
    }

    @Test
    void tenantsSeparados() {
        ConnectionStore s = emptyStore();
        s.save("t1", new StoredConnection("erp", "jdbc:a", "u", null, T, "u"));

        assertThat(s.find("t2", "erp")).isEmpty();
        assertThat(s.delete("t2", "erp")).isFalse();
        assertThat(s.delete("t1", "erp")).isTrue();
    }
}
