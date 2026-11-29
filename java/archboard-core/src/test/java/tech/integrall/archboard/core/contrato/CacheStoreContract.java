package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.dados.cache.CacheStore;

/** Suíte de contrato do {@link CacheStore} (RFC-001, seção 3; RFC-002, seção 6). */
public abstract class CacheStoreContract {

    /** Cache vazio que usa o relógio dado para o TTL. */
    protected abstract CacheStore emptyCache(Clock clock);

    /** Relógio que o teste avança. */
    protected static final class TestClock extends Clock {
        private Instant now = Instant.parse("2026-11-29T12:00:00Z");

        public void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void guardaEDevolve() {
        CacheStore c = emptyCache(new TestClock());
        c.put("t1\u0000ds\u0000p", "valor", Duration.ofMinutes(5));

        assertThat(c.get("t1\u0000ds\u0000p")).contains("valor");
        assertThat(c.get("t1\u0000ds\u0000outro")).isEmpty();
    }

    @Test
    void venceNoTtl() {
        TestClock clock = new TestClock();
        CacheStore c = emptyCache(clock);
        c.put("k", "v", Duration.ofSeconds(30));

        clock.advance(Duration.ofSeconds(29));
        assertThat(c.get("k")).contains("v");
        clock.advance(Duration.ofSeconds(2));
        assertThat(c.get("k")).isEmpty();
    }

    @Test
    void ttlZeroNaoGuarda() {
        CacheStore c = emptyCache(new TestClock());
        c.put("k", "v", Duration.ZERO);

        assertThat(c.get("k")).isEmpty();
    }

    @Test
    void invalidaSoOPrefixo() {
        CacheStore c = emptyCache(new TestClock());
        c.put("t1\u0000vendas\u0000a", 1, Duration.ofMinutes(5));
        c.put("t1\u0000vendas.extra\u0000a", 2, Duration.ofMinutes(5));
        c.put("t2\u0000vendas\u0000a", 3, Duration.ofMinutes(5));

        c.invalidatePrefix("t1\u0000vendas\u0000");

        assertThat(c.get("t1\u0000vendas\u0000a")).isEmpty();
        assertThat(c.get("t1\u0000vendas.extra\u0000a")).contains(2);
        assertThat(c.get("t2\u0000vendas\u0000a")).contains(3);
    }
}
