package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.templates.DashboardTemplate;
import tech.integrall.archboard.core.templates.TemplateStore;

/** Suíte de contrato do {@link TemplateStore} (RFC-004, seção 4). */
public abstract class TemplateStoreContract {

    private static final Instant T0 = Instant.parse("2026-12-04T10:00:00Z");
    private TemplateStore store;

    protected abstract TemplateStore emptyStore();

    @BeforeEach
    void prepararArmazenamento() {
        store = emptyStore();
    }

    private static DashboardTemplate t(String id, Instant at) {
        return new DashboardTemplate(id, DashboardTemplate.TENANT, "Modelo " + id, "Vendas", "{\"schemaVersion\":1}", at, "ana");
    }

    @Test
    void gravaLeEIsolaPorTenant() {
        store.save("tenant-a", t("m1", T0), new byte[] {1, 2});
        assertThat(store.find("tenant-a", "m1")).get().satisfies(m -> {
            assertThat(m.name()).isEqualTo("Modelo m1");
            assertThat(m.category()).isEqualTo("Vendas");
            assertThat(m.source()).isEqualTo(DashboardTemplate.TENANT);
            assertThat(m.documentJson()).contains("schemaVersion");
            assertThat(m.createdAt()).isEqualTo(T0);
        });
        assertThat(store.thumbnail("tenant-a", "m1")).get().isEqualTo(new byte[] {1, 2});
        assertThat(store.find("tenant-b", "m1")).isEmpty();
        assertThat(store.thumbnail("tenant-b", "m1")).isEmpty();
        assertThat(store.list("tenant-b")).isEmpty();
    }

    @Test
    void semMiniaturaListaEmOrdemEApaga() {
        store.save("tenant-a", t("m1", T0), null);
        store.save("tenant-a", t("m2", T0.plusSeconds(60)), null);
        assertThat(store.thumbnail("tenant-a", "m1")).isEmpty();
        assertThat(store.list("tenant-a")).extracting(DashboardTemplate::id).containsExactly("m2", "m1");
        assertThat(store.delete("tenant-b", "m1")).isFalse();
        assertThat(store.delete("tenant-a", "m1")).isTrue();
        assertThat(store.list("tenant-a")).extracting(DashboardTemplate::id).containsExactly("m2");
    }
}
