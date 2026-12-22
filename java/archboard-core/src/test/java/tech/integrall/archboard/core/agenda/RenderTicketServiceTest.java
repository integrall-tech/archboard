package tech.integrall.archboard.core.agenda;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.dados.cache.InMemoryCacheStore;
import tech.integrall.archboard.core.escopo.Scope;

/** Tarefa 2.5: spec scheduled-delivery, "Tíquete de desenho". */
class RenderTicketServiceTest {

    private final MutableClock relogio = new MutableClock(Instant.parse("2026-12-21T12:00:00Z"));
    private final InMemoryCacheStore cache = new InMemoryCacheStore(relogio);
    private final RenderTicketService tiquetes = new RenderTicketService(cache);
    private final Scope escopo = new Scope("t1", "u1", Set.of("DASH_VIEWER"), Map.of("revenda", "A"));

    @Test
    void abreAPublicacaoComOEscopoEnquantoValido() {
        String t = tiquetes.issue("t1", "r1", escopo, Duration.ofSeconds(60));
        assertThat(t).hasSizeGreaterThanOrEqualTo(43);
        assertThat(tiquetes.resolve(t)).contains(new RenderTicket("t1", "r1", escopo));
        assertThat(tiquetes.issue("t1", "r1", escopo, Duration.ofSeconds(60))).isNotEqualTo(t);
        relogio.agora = relogio.agora.plusSeconds(61);
        assertThat(tiquetes.resolve(t)).isEmpty();
    }

    // Cenário: Tíquete usado depois do desenho.
    @Test
    void apagadoAoFimDoDesenho() {
        String t = tiquetes.issue("t1", "r1", escopo, Duration.ofSeconds(60));
        tiquetes.revoke(t);
        assertThat(tiquetes.resolve(t)).isEmpty();
        assertThat(tiquetes.resolve("inventado")).isEmpty();
        assertThat(tiquetes.resolve(null)).isEmpty();
    }

    static final class MutableClock extends Clock {
        Instant agora;

        MutableClock(Instant agora) {
            this.agora = agora;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }
}
