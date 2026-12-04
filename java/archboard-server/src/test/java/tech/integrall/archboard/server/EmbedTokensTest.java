package tech.integrall.archboard.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.erro.UnauthenticatedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.incorporacao.EmbedException;

/** Token de incorporação (ADR-027, item 5): HMAC-SHA256, validade curta, escopo e alvo. */
class EmbedTokensTest {

    static final String CHAVE = "chave-de-teste-com-mais-de-32-bytes-0123456789";
    final Scope ana = new Scope("t1", "ana", Set.of("DASH_VIEWER"), Map.of("filial", "Londrina"));

    @Test
    void emiteEConfere() {
        Clock agora = Clock.fixed(Instant.parse("2026-12-04T12:00:00Z"), ZoneOffset.UTC);
        EmbedTokens t = new EmbedTokens(CHAVE, Duration.ofMinutes(10), agora);
        EmbedTokens.Issued i = t.issue(ana, "r1");
        assertThat(i.expiresAt()).isEqualTo(Instant.parse("2026-12-04T12:10:00Z"));
        EmbedTokens.Claims c = t.verify(i.token());
        assertThat(c.releaseId()).isEqualTo("r1");
        assertThat(c.scope().tenantId()).isEqualTo("t1");
        assertThat(c.scope().roles()).containsExactly("DASH_VIEWER");
        assertThat(c.scope().attributes()).containsEntry("filial", "Londrina");
    }

    // Cenário "Token de incorporação vencido": 401.
    @Test
    void vencidoAdulteradoOuDeOutraChaveE401() {
        EmbedTokens ontem = new EmbedTokens(CHAVE, Duration.ofMinutes(10), Clock.fixed(Instant.parse("2026-12-03T12:00:00Z"), ZoneOffset.UTC));
        EmbedTokens hoje = new EmbedTokens(CHAVE, Duration.ofMinutes(10), Clock.fixed(Instant.parse("2026-12-04T12:00:00Z"), ZoneOffset.UTC));
        assertThatThrownBy(() -> hoje.verify(ontem.issue(ana, "r1").token())).isInstanceOf(UnauthenticatedException.class);
        String token = hoje.issue(ana, "r1").token();
        String[] p = token.split("\\.");
        String outroCorpo = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
                "{\"iss\":\"archboard-embed\",\"sub\":\"ana\",\"tenant\":\"t2\",\"release\":\"r9\",\"exp\":9999999999}".getBytes());
        assertThatThrownBy(() -> hoje.verify(p[0] + "." + outroCorpo + "." + p[2])).isInstanceOf(UnauthenticatedException.class);
        EmbedTokens outraChave = new EmbedTokens("outra-chave-com-mais-de-32-bytes-abcdefghij", Duration.ofMinutes(10), Clock.systemUTC());
        assertThatThrownBy(() -> outraChave.verify(token)).isInstanceOf(UnauthenticatedException.class);
    }

    @Test
    void semChaveOuComChaveCurtaFicaIndisponivel() {
        for (String chave : new String[] {null, "curta"}) {
            EmbedTokens t = new EmbedTokens(chave, Duration.ofMinutes(10), Clock.systemUTC());
            assertThat(t.available()).isFalse();
            assertThatThrownBy(() -> t.issue(ana, "r1")).isInstanceOfSatisfying(EmbedException.class,
                    e -> assertThat(e.code()).isEqualTo(EmbedException.UNAVAILABLE));
        }
    }
}
