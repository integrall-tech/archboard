package tech.integrall.archboard.server;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import tech.integrall.archboard.core.erro.UnauthenticatedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.incorporacao.EmbedException;

/**
 * Tokens de incorporação por iframe (ADR-027, item 5, e adendo da D.5): JWT assinado com HMAC-SHA256 pela
 * {@code embed.signing-key}, com o escopo do usuário que pediu, a publicação alvo e validade de {@code embed.token-ttl}.
 */
public final class EmbedTokens {

    /** Emissor dos tokens de incorporação; distingue-os dos tokens do provedor OIDC. */
    public static final String ISSUER = "archboard-embed";

    private final byte[] key;
    private final Duration ttl;
    private final Clock clock;

    /** @param signingKey {@code null} ou com menos de 32 bytes: a incorporação fica indisponível */
    public EmbedTokens(String signingKey, Duration ttl, Clock clock) {
        byte[] k = signingKey == null ? null : signingKey.getBytes(StandardCharsets.UTF_8);
        this.key = k != null && k.length >= 32 ? k : null;
        this.ttl = ttl;
        this.clock = clock;
    }

    public boolean available() {
        return key != null;
    }

    /** Token emitido e quando vence. */
    public record Issued(String token, Instant expiresAt) {
    }

    /** Escopo e publicação de um token conferido. */
    public record Claims(Scope scope, String releaseId) {
    }

    public Issued issue(Scope scope, String releaseId) {
        if (key == null) {
            throw new EmbedException(EmbedException.UNAVAILABLE, Map.of());
        }
        Instant agora = clock.instant();
        Instant vence = agora.plus(ttl);
        JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer(ISSUER).subject(scope.userId()).jwtID(UUID.randomUUID().toString())
                .claim("tenant", scope.tenantId()).claim("roles", List.copyOf(scope.roles())).claim("scope", scope.attributes())
                .claim("release", releaseId).issueTime(Date.from(agora)).expirationTime(Date.from(vence)).build();
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(key));
            return new Issued(jwt.serialize(), vence);
        } catch (JOSEException e) {
            throw new EmbedException(EmbedException.UNAVAILABLE, Map.of());
        }
    }

    /** Confere assinatura, emissor e validade; qualquer falha é 401. */
    public Claims verify(String token) {
        if (key == null) {
            throw new UnauthenticatedException();
        }
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(new MACVerifier(key))) {
                throw new UnauthenticatedException();
            }
            JWTClaimsSet c = jwt.getJWTClaimsSet();
            Date exp = c.getExpirationTime();
            if (!ISSUER.equals(c.getIssuer()) || exp == null || !exp.toInstant().isAfter(clock.instant())) {
                throw new UnauthenticatedException();
            }
            String tenant = c.getStringClaim("tenant");
            String release = c.getStringClaim("release");
            if (tenant == null || release == null || c.getSubject() == null) {
                throw new UnauthenticatedException();
            }
            Set<String> roles = new HashSet<>();
            List<String> r = c.getStringListClaim("roles");
            if (r != null) {
                roles.addAll(r);
            }
            Map<String, Object> attrs = c.getJSONObjectClaim("scope");
            return new Claims(new Scope(tenant, c.getSubject(), roles, attrs == null ? Map.of() : attrs), release);
        } catch (ParseException | JOSEException | IllegalArgumentException e) {
            throw new UnauthenticatedException();
        }
    }
}
