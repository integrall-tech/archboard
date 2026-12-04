package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.arquivos.AssetStore;
import tech.integrall.archboard.core.arquivos.StoredAsset;
import tech.integrall.archboard.core.dados.catalogo.DatasetStore;
import tech.integrall.archboard.core.pacotes.PackageImportBatch;
import tech.integrall.archboard.core.pacotes.PackageImportStore;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;

/**
 * Suíte de contrato do {@link PackageImportStore} (ADR-028): tudo ou nada. Cenário "Falha no meio da importação":
 * nenhum painel do pacote é gravado.
 */
public abstract class PackageImportStoreContract {

    protected static final String TENANT = "tenant-a";
    private static final Instant T0 = Instant.parse("2026-12-04T10:00:00Z");
    private static final String DOC = "{\"schemaVersion\":1,\"name\":\"P\"}";

    /** Lojas vazias, a de importação e as de leitura sobre o mesmo armazenamento. */
    protected abstract Stores emptyStores();

    public record Stores(PackageImportStore imports, DashboardStore dashboards, DatasetStore datasets, AssetStore assets) {
    }

    private static DashboardDraft draft(String id, String name) {
        return new DashboardDraft(id, name, DOC, T0, "ana", T0, "ana", null);
    }

    private static PackageImportBatch.AssetWrite asset(String id) {
        return new PackageImportBatch.AssetWrite(new StoredAsset(id, id + ".png", "image/png", 2, "ab".repeat(32), T0, "ana"), new byte[] {1, 2});
    }

    @Test
    void gravaOLoteInteiro() {
        Stores s = emptyStores();
        s.dashboards().insert(TENANT, draft("existente", "Antigo"));
        s.imports().importAll(TENANT, new PackageImportBatch(List.of(draft("p1", "Novo")),
                List.of(new DashboardDraft("existente", "Substituído", DOC, T0, "ana", T0.plusSeconds(60), "bia", null)),
                List.of(new PackageImportBatch.DatasetWrite("vendas.total", "{\"key\":\"vendas.total\"}", "bia", T0)), List.of(asset("a1"))));
        assertThat(s.dashboards().find(TENANT, "p1")).isPresent();
        assertThat(s.dashboards().find(TENANT, "existente")).get().extracting(DashboardDraft::name).isEqualTo("Substituído");
        assertThat(s.datasets().find(TENANT, "vendas.total")).isPresent();
        assertThat(s.assets().content(TENANT, "a1")).get().isEqualTo(new byte[] {1, 2});
        assertThat(s.dashboards().find("tenant-b", "p1")).isEmpty();
    }

    @Test
    void falhaNoMeioNaoGravaNada() {
        Stores s = emptyStores();
        s.dashboards().insert(TENANT, draft("existente", "Antigo"));
        // O último painel do lote repete um id que já existe: o lote inteiro falha.
        PackageImportBatch lote = new PackageImportBatch(List.of(draft("p1", "Novo"), draft("p2", "Outro"), draft("existente", "Repetido")),
                List.of(new DashboardDraft("existente", "Substituído", DOC, T0, "ana", T0.plusSeconds(60), "bia", null)),
                List.of(new PackageImportBatch.DatasetWrite("vendas.total", "{\"key\":\"vendas.total\"}", "bia", T0)), List.of(asset("a1")));
        assertThatThrownBy(() -> s.imports().importAll(TENANT, lote)).isInstanceOf(RuntimeException.class);
        assertThat(s.dashboards().find(TENANT, "p1")).isEmpty();
        assertThat(s.dashboards().find(TENANT, "p2")).isEmpty();
        assertThat(s.dashboards().find(TENANT, "existente")).get().extracting(DashboardDraft::name).isEqualTo("Antigo");
        assertThat(s.datasets().find(TENANT, "vendas.total")).isEmpty();
        assertThat(s.assets().find(TENANT, "a1")).isEmpty();
    }
}
