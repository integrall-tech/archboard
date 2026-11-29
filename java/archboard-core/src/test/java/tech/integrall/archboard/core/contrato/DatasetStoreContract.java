package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.dados.catalogo.DatasetStore;

/** Suíte de contrato do {@link DatasetStore}: tenant e plataforma separados. */
public abstract class DatasetStoreContract {

    protected abstract DatasetStore emptyStore();

    private static String def(String key) {
        return "{\"key\":\"" + key + "\",\"name\":\"" + key + "\"}";
    }

    @Test
    void gravaLeListaEExcluiNoTenant() {
        DatasetStore s = emptyStore();
        s.save("t1", "b.ds", def("b.ds"), "u", Instant.now());
        s.save("t1", "a.ds", def("a.ds"), "u", Instant.now());
        s.save("t1", "a.ds", def("a.ds").replace("\"name\":\"a.ds\"", "\"name\":\"novo\""), "u", Instant.now());

        assertThat(s.find("t1", "a.ds")).hasValueSatisfying(j -> assertThat(j).contains("novo"));
        assertThat(s.list("t1")).hasSize(2);
        assertThat(s.delete("t1", "a.ds")).isTrue();
        assertThat(s.delete("t1", "a.ds")).isFalse();
        assertThat(s.find("t1", "a.ds")).isEmpty();
    }

    @Test
    void tenantsSeparados() {
        DatasetStore s = emptyStore();
        s.save("t1", "x", def("x"), "u", Instant.now());

        assertThat(s.find("t2", "x")).isEmpty();
        assertThat(s.list("t2")).isEmpty();
        assertThat(s.delete("t2", "x")).isFalse();
        assertThat(s.find("t1", "x")).isPresent();
    }

    @Test
    void plataformaSeparadaDoTenant() {
        DatasetStore s = emptyStore();
        s.savePlatform("ibge.ufs", def("ibge.ufs"), "root", Instant.now());

        assertThat(s.findPlatform("ibge.ufs")).isPresent();
        assertThat(s.find("t1", "ibge.ufs")).as("plataforma não é tenant").isEmpty();
        assertThat(s.listPlatform()).hasSize(1);
        assertThat(s.deletePlatform("ibge.ufs")).isTrue();
        assertThat(s.findPlatform("ibge.ufs")).isEmpty();
    }
}
