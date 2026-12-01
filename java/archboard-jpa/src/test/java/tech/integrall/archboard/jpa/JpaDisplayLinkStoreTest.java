package tech.integrall.archboard.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.painel.exibicao.DisplayLink;

/** ADR-024 no PostgreSQL: links por tenant, busca pelo hash do token e hash único. */
class JpaDisplayLinkStoreTest {

    private final JpaDisplayLinkStore store = new JpaDisplayLinkStore(PostgresDeTeste.persistence());
    private final Instant agora = Instant.parse("2026-12-01T12:00:00Z");

    @BeforeEach
    void limpar() {
        PostgresDeTeste.limpar();
    }

    private DisplayLink link(String tenant, String id, String release, String hash) {
        return new DisplayLink(id, tenant, "d1", release, "TV " + id, hash, Map.of("vendedorId", 42, "filiais", List.of("mga", "ldb")),
                agora.plus(30, ChronoUnit.DAYS), agora, "ana", null, null, null);
    }

    @Test
    void gravaLeRevogaEBuscaPeloHash() {
        String hash = "a".repeat(64);
        store.save(link("t1", "l1", "r1", hash));
        store.save(link("t1", "l2", "r1", "b".repeat(64)));
        store.save(link("t2", "l3", "r1", "c".repeat(64)));

        DisplayLink lido = store.findByTokenHash(hash).orElseThrow();
        assertThat(lido.attributes()).isEqualTo(Map.of("vendedorId", 42, "filiais", List.of("mga", "ldb")));
        assertThat(store.list("t1", "r1")).extracting(DisplayLink::id).containsExactlyInAnyOrder("l1", "l2");
        // Outro tenant não lê pelo id.
        assertThat(store.find("t2", "l1")).isEmpty();

        store.save(lido.revoked(agora.plusSeconds(60), "paulo").used(agora.plusSeconds(30)));
        DisplayLink revogado = store.find("t1", "l1").orElseThrow();
        assertThat(revogado.status(agora.plusSeconds(120))).isEqualTo(DisplayLink.Status.REVOKED);
        assertThat(revogado.revokedBy()).isEqualTo("paulo");
        assertThat(revogado.lastUsedAt()).isEqualTo(agora.plusSeconds(30));
    }

    @Test
    void hashDeTokenEUnico() {
        store.save(link("t1", "l1", "r1", "d".repeat(64)));
        assertThatThrownBy(() -> store.save(link("t2", "l9", "r9", "d".repeat(64)))).isInstanceOf(RuntimeException.class);
    }
}
