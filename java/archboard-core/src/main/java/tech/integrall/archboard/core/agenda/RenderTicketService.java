package tech.integrall.archboard.core.agenda;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import tech.integrall.archboard.core.dados.cache.CacheStore;
import tech.integrall.archboard.core.escopo.Scope;

/**
 * Tíquetes de desenho (ADR-031, item 6; spec scheduled-delivery, "Tíquete de desenho"): opacos, aleatórios (256
 * bits), guardados no {@link CacheStore} pelo resumo SHA-256, válidos por {@code render.timeout} e apagados ao fim do
 * desenho. Não são assinados e não pedem segredo.
 */
public final class RenderTicketService {

    private static final String PREFIX = "render-ticket:";
    private static final int TOKEN_BYTES = 32;

    private final CacheStore cache;
    private final SecureRandom random;

    public RenderTicketService(CacheStore cache) {
        this(cache, new SecureRandom());
    }

    RenderTicketService(CacheStore cache, SecureRandom random) {
        this.cache = Objects.requireNonNull(cache, "cache");
        this.random = Objects.requireNonNull(random, "random");
    }

    /** Emite um tíquete para a publicação com o escopo do destinatário; devolve o texto do tíquete. */
    public String issue(String tenantId, String releaseId, Scope scope, Duration ttl) {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        cache.put(key(token), new RenderTicket(tenantId, releaseId, scope), ttl);
        return token;
    }

    /** O que o tíquete abre, enquanto válido. */
    public Optional<RenderTicket> resolve(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        return cache.get(key(token)).filter(RenderTicket.class::isInstance).map(RenderTicket.class::cast);
    }

    /** Apaga o tíquete ao fim do desenho: a próxima chamada com ele é recusada. */
    public void revoke(String token) {
        cache.invalidatePrefix(key(token));
    }

    private static String key(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return PREFIX + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }
}
