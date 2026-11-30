package tech.integrall.archboard.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;

/**
 * Gravação otimista no PostgreSQL (ADR-023): duas gravações simultâneas com a mesma revisão lida, e só uma
 * passa. A trava da linha impede que as duas confiram antes de qualquer uma gravar.
 */
class GravacaoConcorrenteTest {

    private static final Instant T0 = Instant.parse("2026-11-30T10:00:00Z");

    @Test
    void soUmaDeDuasGravacoesComAMesmaRevisaoPassa() throws Exception {
        PostgresDeTeste.limpar();
        JpaDashboardStore store = new JpaDashboardStore(PostgresDeTeste.persistence());
        String id = UUID.randomUUID().toString();
        String doc = "{\"schemaVersion\":1,\"id\":\"" + id + "\",\"name\":\"Vendas\",\"layout\":{\"mode\":\"grid\"},\"widgets\":[]}";
        DashboardDraft d = store.insert("tenant-a", new DashboardDraft(id, "Vendas", doc, T0, "u1", T0, "u1", null));

        for (int rodada = 0; rodada < 10; rodada++) {
            Instant lida = store.find("tenant-a", id).orElseThrow().updatedAt();
            CountDownLatch largada = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                List<Future<Optional<DashboardDraft>>> gravacoes = List.of(1, 2).stream().map(aba -> pool.submit(() -> {
                    largada.await();
                    Instant agora = lida.plusSeconds(aba);
                    return store.updateIfUnchanged("tenant-a", d.withContent("Aba " + aba, doc, agora, "u" + aba), lida);
                })).toList();
                largada.countDown();
                long passaram = 0;
                for (var g : gravacoes) {
                    passaram += g.get().isPresent() ? 1 : 0;
                }
                assertThat(passaram).as("rodada %d", rodada).isEqualTo(1);
            } finally {
                pool.shutdownNow();
            }
        }
    }
}
