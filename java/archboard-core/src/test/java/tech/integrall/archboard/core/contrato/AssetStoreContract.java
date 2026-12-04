package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.arquivos.AssetStore;
import tech.integrall.archboard.core.arquivos.StoredAsset;

/**
 * Suíte de contrato do {@link AssetStore} (RFC-003, seção 4). Toda implementação, a padrão e a do hospedeiro,
 * estende esta classe e fornece o armazenamento.
 */
public abstract class AssetStoreContract {

    protected static final String TENANT_A = "tenant-a";
    protected static final String TENANT_B = "tenant-b";
    private static final Instant T0 = Instant.parse("2026-12-04T10:00:00Z");

    private AssetStore store;

    protected abstract AssetStore emptyStore();

    @BeforeEach
    void prepararArmazenamento() {
        store = emptyStore();
    }

    private static StoredAsset arquivo(String id, Instant at) {
        return new StoredAsset(id, id + ".png", "image/png", 3, "ab".repeat(32), at, "ana");
    }

    @Test
    void gravaLeConteudoEIsolaPorTenant() {
        store.save(TENANT_A, arquivo("a1", T0), new byte[] {1, 2, 3});
        assertThat(store.find(TENANT_A, "a1")).get().extracting(StoredAsset::mediaType).isEqualTo("image/png");
        assertThat(store.content(TENANT_A, "a1")).get().isEqualTo(new byte[] {1, 2, 3});
        assertThat(store.find(TENANT_B, "a1")).isEmpty();
        assertThat(store.content(TENANT_B, "a1")).isEmpty();
        assertThat(store.list(TENANT_B)).isEmpty();
    }

    @Test
    void listaDoMaisRecenteAoMaisAntigoEApaga() {
        store.save(TENANT_A, arquivo("a1", T0), new byte[] {1});
        store.save(TENANT_A, arquivo("a2", T0.plusSeconds(60)), new byte[] {2});
        assertThat(store.list(TENANT_A)).extracting(StoredAsset::id).containsExactly("a2", "a1");
        assertThat(store.delete(TENANT_B, "a1")).isFalse();
        assertThat(store.delete(TENANT_A, "a1")).isTrue();
        assertThat(store.delete(TENANT_A, "a1")).isFalse();
        assertThat(store.list(TENANT_A)).extracting(StoredAsset::id).containsExactly("a2");
    }
}
