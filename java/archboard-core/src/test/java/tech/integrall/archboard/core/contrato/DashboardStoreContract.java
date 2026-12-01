package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;
import tech.integrall.archboard.core.painel.armazenamento.DashboardRelease;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;
import tech.integrall.archboard.core.painel.armazenamento.DashboardVersion;
import tech.integrall.archboard.core.painel.armazenamento.ReleaseTarget;

/**
 * Suíte de contrato do {@link DashboardStore} (constituição, qualidade 1; ADR-002). Toda implementação,
 * a padrão e a do hospedeiro, estende esta classe e fornece o armazenamento.
 */
public abstract class DashboardStoreContract {

    protected static final String TENANT_A = "tenant-a";
    protected static final String TENANT_B = "tenant-b";

    /** Instantes truncados em microssegundos: é a precisão do PostgreSQL. */
    private static final Instant T0 = Instant.parse("2026-11-29T10:00:00Z");

    private DashboardStore store;

    /** Armazenamento vazio, sem nenhum painel de nenhum tenant. */
    protected abstract DashboardStore emptyStore();

    @BeforeEach
    void prepararArmazenamento() {
        store = emptyStore();
    }

    protected static DashboardDraft rascunho(String nome) {
        String id = UUID.randomUUID().toString();
        return new DashboardDraft(id, nome, documento(id, nome), T0, "u1", T0, "u1", null);
    }

    private static String documento(String id, String nome) {
        return "{\"schemaVersion\":1,\"id\":\"" + id + "\",\"name\":\"" + nome
                + "\",\"layout\":{\"mode\":\"grid\"},\"widgets\":[],\"x-desconhecido\":{\"a\":[1,2]}}";
    }

    private DashboardVersion versao(DashboardDraft d, String rotulo) {
        return new DashboardVersion(null, d.id(), 0, d.documentJson(), rotulo, T0, "u1");
    }

    private DashboardRelease publicacao(DashboardDraft d, List<ReleaseTarget> destinos) {
        return new DashboardRelease(null, d.id(), 0, d.documentJson(), List.of("vendas.total"), destinos, T0, "u1");
    }

    // ---------------------------------------------------------------------------------------------
    // Rascunho

    @Test
    void gravaELeORascunhoComODocumentoIntacto() {
        DashboardDraft d = store.insert(TENANT_A, rascunho("Vendas"));

        assertThat(store.find(TENANT_A, d.id())).hasValueSatisfying(lido -> {
            assertThat(lido.name()).isEqualTo("Vendas");
            assertThat(lido.documentJson()).contains("\"x-desconhecido\"");
            assertThat(lido.createdAt()).isEqualTo(T0);
            assertThat(lido.activeReleaseId()).isNull();
        });
    }

    @Test
    void atualizaORascunhoSemMudarACriacao() {
        DashboardDraft d = store.insert(TENANT_A, rascunho("Vendas"));
        Instant depois = T0.plus(1, ChronoUnit.HOURS);

        var gravado = store.update(TENANT_A, d.withContent("Vendas 2", d.documentJson().replace("Vendas", "Vendas 2"), depois, "u2"));

        assertThat(gravado).isPresent();
        assertThat(store.find(TENANT_A, d.id())).hasValueSatisfying(lido -> {
            assertThat(lido.name()).isEqualTo("Vendas 2");
            assertThat(lido.updatedAt()).isEqualTo(depois);
            assertThat(lido.updatedBy()).isEqualTo("u2");
            assertThat(lido.createdBy()).isEqualTo("u1");
        });
    }

    @Test
    void gravacaoCondicionalComARevisaoAtual() {
        DashboardDraft d = store.insert(TENANT_A, rascunho("Vendas"));
        Instant depois = T0.plus(1, ChronoUnit.HOURS);

        var gravado = store.updateIfUnchanged(TENANT_A, d.withContent("Vendas 2", d.documentJson(), depois, "u2"), T0);

        assertThat(gravado).hasValueSatisfying(g -> assertThat(g.updatedAt()).isEqualTo(depois));
        assertThat(store.find(TENANT_A, d.id())).hasValueSatisfying(lido -> assertThat(lido.name()).isEqualTo("Vendas 2"));
    }

    @Test
    void gravacaoCondicionalRecusaRevisaoAntiga() {
        DashboardDraft d = store.insert(TENANT_A, rascunho("Vendas"));
        Instant t1 = T0.plus(1, ChronoUnit.HOURS);
        store.update(TENANT_A, d.withContent("Outra aba", d.documentJson(), t1, "u2"));

        var gravado = store.updateIfUnchanged(TENANT_A, d.withContent("Esta aba", d.documentJson(), t1.plusSeconds(1), "u3"), T0);

        assertThat(gravado).isEmpty();
        assertThat(store.find(TENANT_A, d.id())).hasValueSatisfying(lido -> {
            assertThat(lido.name()).isEqualTo("Outra aba");
            assertThat(lido.updatedAt()).isEqualTo(t1);
        });
    }

    @Test
    void gravacaoCondicionalNaoAlcancaOutroTenant() {
        DashboardDraft d = store.insert(TENANT_A, rascunho("Vendas"));

        var gravado = store.updateIfUnchanged(TENANT_B, d.withContent("Invasor", d.documentJson(), T0.plusSeconds(5), "x"), T0);

        assertThat(gravado).isEmpty();
        assertThat(store.find(TENANT_A, d.id())).hasValueSatisfying(lido -> assertThat(lido.name()).isEqualTo("Vendas"));
    }

    @Test
    void listaPorNomeSoOsDoTenant() {
        store.insert(TENANT_A, rascunho("Metas"));
        store.insert(TENANT_A, rascunho("Comercial"));
        store.insert(TENANT_B, rascunho("Outro tenant"));

        assertThat(store.list(TENANT_A)).extracting(DashboardDraft::name).containsExactly("Comercial", "Metas");
    }

    @Test
    void excluiComVersoesEPublicacoes() {
        DashboardDraft d = store.insert(TENANT_A, rascunho("Vendas"));
        store.addVersion(TENANT_A, versao(d, null));
        DashboardRelease r = store.addRelease(TENANT_A, publicacao(d, List.of(new ReleaseTarget("home", null, null))));

        assertThat(store.delete(TENANT_A, d.id())).isTrue();

        assertThat(store.find(TENANT_A, d.id())).isEmpty();
        assertThat(store.versions(TENANT_A, d.id())).isEmpty();
        assertThat(store.release(TENANT_A, r.id())).isEmpty();
        assertThat(store.activeReleasesFor(TENANT_A, "home", "u9", Set.of())).isEmpty();
        assertThat(store.delete(TENANT_A, d.id())).isFalse();
    }

    // ---------------------------------------------------------------------------------------------
    // Isolamento por tenant

    @Test
    void outroTenantNaoEnxergaNada() {
        DashboardDraft d = store.insert(TENANT_A, rascunho("Vendas"));
        store.addVersion(TENANT_A, versao(d, null));
        DashboardRelease r = store.addRelease(TENANT_A, publicacao(d, List.of(new ReleaseTarget(null, null, null))));

        assertThat(store.find(TENANT_B, d.id())).isEmpty();
        assertThat(store.list(TENANT_B)).isEmpty();
        assertThat(store.versions(TENANT_B, d.id())).isEmpty();
        assertThat(store.version(TENANT_B, d.id(), 1)).isEmpty();
        assertThat(store.release(TENANT_B, r.id())).isEmpty();
        assertThat(store.releases(TENANT_B, d.id())).isEmpty();
        assertThat(store.activeReleasesFor(TENANT_B, null, "u1", Set.of())).isEmpty();
    }

    @Test
    void outroTenantNaoAlteraNada() {
        DashboardDraft d = store.insert(TENANT_A, rascunho("Vendas"));
        DashboardRelease r = store.addRelease(TENANT_A, publicacao(d, List.of()));

        assertThat(store.update(TENANT_B, d.withContent("Invadido", d.documentJson(), T0, "intruso"))).isEmpty();
        assertThat(store.activateRelease(TENANT_B, d.id(), r.id())).isFalse();
        assertThat(store.delete(TENANT_B, d.id())).isFalse();

        assertThat(store.find(TENANT_A, d.id())).hasValueSatisfying(lido -> assertThat(lido.name()).isEqualTo("Vendas"));
    }

    @Test
    void mesmoIdEmDoisTenantsSaoPaineisDistintos() {
        DashboardDraft a = rascunho("Do A");
        DashboardDraft b = new DashboardDraft(a.id(), "Do B", a.documentJson(), T0, "u1", T0, "u1", null);
        store.insert(TENANT_A, a);
        store.insert(TENANT_B, b);

        assertThat(store.find(TENANT_A, a.id())).hasValueSatisfying(d -> assertThat(d.name()).isEqualTo("Do A"));
        assertThat(store.find(TENANT_B, a.id())).hasValueSatisfying(d -> assertThat(d.name()).isEqualTo("Do B"));
    }

    // ---------------------------------------------------------------------------------------------
    // Versões

    @Test
    void versoesSaoNumeradasEmSequenciaEListadasDaMaisRecente() {
        DashboardDraft d = store.insert(TENANT_A, rascunho("Vendas"));

        DashboardVersion v1 = store.addVersion(TENANT_A, versao(d, "primeira"));
        DashboardVersion v2 = store.addVersion(TENANT_A, versao(d, null));

        assertThat(v1.number()).isEqualTo(1);
        assertThat(v2.number()).isEqualTo(2);
        assertThat(v1.id()).isNotNull().isNotEqualTo(v2.id());
        assertThat(store.versions(TENANT_A, d.id())).extracting(DashboardVersion::number).containsExactly(2, 1);
        assertThat(store.version(TENANT_A, d.id(), 1)).hasValueSatisfying(v -> assertThat(v.label()).isEqualTo("primeira"));
    }

    @Test
    void versaoNaoMudaQuandoORascunhoMuda() {
        DashboardDraft d = store.insert(TENANT_A, rascunho("Vendas"));
        store.addVersion(TENANT_A, versao(d, null));

        store.update(TENANT_A, d.withContent("Mudou", d.documentJson().replace("Vendas", "Mudou"), T0, "u2"));

        assertThat(store.version(TENANT_A, d.id(), 1)).hasValueSatisfying(v ->
                assertThat(v.documentJson()).contains("\"Vendas\"").doesNotContain("Mudou"));
    }

    // ---------------------------------------------------------------------------------------------
    // Publicações

    @Test
    void publicarTornaAPublicacaoAtiva() {
        DashboardDraft d = store.insert(TENANT_A, rascunho("Vendas"));

        DashboardRelease r1 = store.addRelease(TENANT_A, publicacao(d, List.of()));
        DashboardRelease r2 = store.addRelease(TENANT_A, publicacao(d, List.of()));

        assertThat(r1.number()).isEqualTo(1);
        assertThat(r2.number()).isEqualTo(2);
        assertThat(store.find(TENANT_A, d.id())).hasValueSatisfying(x -> assertThat(x.activeReleaseId()).isEqualTo(r2.id()));
        assertThat(store.releases(TENANT_A, d.id())).extracting(DashboardRelease::number).containsExactly(2, 1);
    }

    @Test
    void publicacaoGuardaDocumentoDatasetsEDestinos() {
        DashboardDraft d = store.insert(TENANT_A, rascunho("Vendas"));
        List<ReleaseTarget> destinos = List.of(new ReleaseTarget("home.vendedor", "VENDEDOR", null),
                new ReleaseTarget(null, null, "u42"));

        DashboardRelease r = store.addRelease(TENANT_A, publicacao(d, destinos));

        assertThat(store.release(TENANT_A, r.id())).hasValueSatisfying(lida -> {
            assertThat(lida.documentJson()).isEqualTo(d.documentJson());
            assertThat(lida.datasets()).containsExactly("vendas.total");
            assertThat(lida.targets()).containsExactlyInAnyOrderElementsOf(destinos);
            assertThat(lida.publishedBy()).isEqualTo("u1");
        });
    }

    @Test
    void publicacaoNaoMudaQuandoORascunhoMuda() {
        DashboardDraft d = store.insert(TENANT_A, rascunho("Vendas"));
        DashboardRelease r = store.addRelease(TENANT_A, publicacao(d, List.of()));

        store.update(TENANT_A, d.withContent("Mudou", d.documentJson().replace("Vendas", "Mudou"), T0, "u2"));

        assertThat(store.release(TENANT_A, r.id())).hasValueSatisfying(lida ->
                assertThat(lida.documentJson()).contains("\"Vendas\"").doesNotContain("Mudou"));
    }

    @Test
    void reverterReativaPublicacaoAnterior() {
        DashboardDraft d = store.insert(TENANT_A, rascunho("Vendas"));
        DashboardRelease r1 = store.addRelease(TENANT_A, publicacao(d, List.of()));
        store.addRelease(TENANT_A, publicacao(d, List.of()));

        assertThat(store.activateRelease(TENANT_A, d.id(), r1.id())).isTrue();

        assertThat(store.find(TENANT_A, d.id())).hasValueSatisfying(x -> assertThat(x.activeReleaseId()).isEqualTo(r1.id()));
    }

    @Test
    void naoAtivaPublicacaoDeOutroPainel() {
        DashboardDraft d1 = store.insert(TENANT_A, rascunho("Um"));
        DashboardDraft d2 = store.insert(TENANT_A, rascunho("Dois"));
        DashboardRelease deD2 = store.addRelease(TENANT_A, publicacao(d2, List.of()));

        assertThat(store.activateRelease(TENANT_A, d1.id(), deD2.id())).isFalse();
        assertThat(store.find(TENANT_A, d1.id())).hasValueSatisfying(x -> assertThat(x.activeReleaseId()).isNull());
    }

    @Test
    void destinoAlcancaPorSlotPapelEUsuario() {
        DashboardDraft vendedor = store.insert(TENANT_A, rascunho("Do vendedor"));
        DashboardRelease rv = store.addRelease(TENANT_A, publicacao(vendedor,
                List.of(new ReleaseTarget("home", "VENDEDOR", null))));
        DashboardDraft pessoal = store.insert(TENANT_A, rascunho("Pessoal"));
        DashboardRelease rp = store.addRelease(TENANT_A, publicacao(pessoal,
                List.of(new ReleaseTarget(null, null, "u42"))));

        assertThat(store.activeReleasesFor(TENANT_A, "home", "u1", Set.of("VENDEDOR")))
                .extracting(DashboardRelease::id).containsExactly(rv.id());
        assertThat(store.activeReleasesFor(TENANT_A, "home", "u1", Set.of("GESTOR"))).isEmpty();
        assertThat(store.activeReleasesFor(TENANT_A, "outro-slot", "u1", Set.of("VENDEDOR"))).isEmpty();
        assertThat(store.activeReleasesFor(TENANT_A, "home", "u42", Set.of()))
                .extracting(DashboardRelease::id).containsExactly(rp.id());
        assertThat(store.activeReleasesFor(TENANT_A, null, "u1", Set.of("VENDEDOR")))
                .as("slot nulo vale qualquer slot").extracting(DashboardRelease::id).containsExactly(rv.id());
    }

    @Test
    void publicacaoInativaNaoAlcancaNinguem() {
        DashboardDraft d = store.insert(TENANT_A, rascunho("Vendas"));
        DashboardRelease antiga = store.addRelease(TENANT_A, publicacao(d, List.of(new ReleaseTarget("home", null, null))));
        DashboardRelease nova = store.addRelease(TENANT_A, publicacao(d, List.of(new ReleaseTarget("outro", null, null))));

        assertThat(store.activeReleasesFor(TENANT_A, "home", "u1", Set.of())).isEmpty();
        assertThat(store.activeReleasesFor(TENANT_A, "outro", "u1", Set.of()))
                .extracting(DashboardRelease::id).containsExactly(nova.id());
        assertThat(antiga.id()).isNotEqualTo(nova.id());
    }
}
