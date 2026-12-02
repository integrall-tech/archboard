package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;
import static tech.integrall.archboard.core.dados.conexao.ConnectionKind.HTTP;
import static tech.integrall.archboard.core.dados.conexao.ConnectionKind.JDBC;
import static tech.integrall.archboard.core.dados.conexao.ConnectionKind.MQTT;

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
        s.save("t1", new StoredConnection("erp", JDBC, "jdbc:postgresql://h/db", "leitor", null, new EncryptedSecret("k1", "AAAA"), T, "u"));

        assertThat(s.find("t1", "erp")).hasValueSatisfying(c -> {
            assertThat(c.url()).isEqualTo("jdbc:postgresql://h/db");
            assertThat(c.secret()).isEqualTo(new EncryptedSecret("k1", "AAAA"));
            assertThat(c.updatedAt()).isEqualTo(T);
        });
    }

    @Test
    void semSegredoERegravacao() {
        ConnectionStore s = emptyStore();
        s.save("t1", new StoredConnection("erp", JDBC, "jdbc:a", "u", null, null, T, "u"));
        s.save("t1", new StoredConnection("erp", JDBC, "jdbc:b", "u", null, null, T, "u"));

        assertThat(s.list("t1")).singleElement().satisfies(c -> {
            assertThat(c.url()).isEqualTo("jdbc:b");
            assertThat(c.secret()).isNull();
        });
    }

    @Test
    void tenantsSeparados() {
        ConnectionStore s = emptyStore();
        s.save("t1", new StoredConnection("erp", JDBC, "jdbc:a", "u", null, null, T, "u"));

        assertThat(s.find("t2", "erp")).isEmpty();
        assertThat(s.delete("t2", "erp")).isFalse();
        assertThat(s.delete("t1", "erp")).isTrue();
    }

    // ADR-025, item 3: tipo, cabeçalho secreto e conexão sem usuário.
    @Test
    void conexoesDeSaidaComTipo() {
        ConnectionStore s = emptyStore();
        s.save("t1", new StoredConnection("erp.api", HTTP,
                "https://api.exemplo.com/v1", null, "Authorization", new EncryptedSecret("k1", "BBBB"), T, "u"));
        s.save("t1", new StoredConnection("fabrica", MQTT, "ssl://broker.exemplo.com:8883", "painel", null, null, T, "u"));

        assertThat(s.find("t1", "erp.api")).hasValueSatisfying(c -> {
            assertThat(c.kind()).isEqualTo(HTTP);
            assertThat(c.username()).isNull();
            assertThat(c.secretName()).isEqualTo("Authorization");
            assertThat(c.secret()).isEqualTo(new EncryptedSecret("k1", "BBBB"));
        });
        assertThat(s.find("t1", "fabrica")).hasValueSatisfying(c -> {
            assertThat(c.kind()).isEqualTo(MQTT);
            assertThat(c.url()).isEqualTo("ssl://broker.exemplo.com:8883");
            assertThat(c.secretName()).isNull();
        });
    }
}
