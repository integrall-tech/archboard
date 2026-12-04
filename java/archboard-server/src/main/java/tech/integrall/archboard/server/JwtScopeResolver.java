package tech.integrall.archboard.server;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import tech.integrall.archboard.core.erro.UnauthenticatedException;
import tech.integrall.archboard.core.escopo.RequestContext;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.escopo.ScopeResolver;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Escopo pelo JWT no modo serviço (ADR-027, itens 1 e 2; RFC-001, seção 7). O token vem em
 * {@code Authorization: Bearer}; o emissor ({@code iss}) precisa estar em {@code server.jwt.issuers}, e a assinatura é
 * conferida com o JWKS que a descoberta OIDC do emissor publica. Validade, emissor e, se configurado, público
 * ({@code aud}) também. As claims viram o escopo: {@code tenant}, {@code sub}, {@code roles} (lista) e {@code scope}
 * (objeto de atributos; o {@code scope} texto do OAuth é ignorado). Qualquer falha responde 401; o servidor não guarda
 * senha nem sessão.
 */
public final class JwtScopeResolver implements ScopeResolver {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String BEARER = "Bearer ";

    private final Set<String> issuers;
    private final String audience;
    private final Function<String, JwtDecoder> decoderFactory;
    private final Map<String, JwtDecoder> decoders = new ConcurrentHashMap<>();
    private EmbedTokens embed;
    private AcessoDeIncorporacao embedAccess;

    /**
     * Aceita também os tokens de incorporação (emissor {@link EmbedTokens#ISSUER}), só nas rotas que
     * {@link AcessoDeIncorporacao} abre (adendo da D.5 ao ADR-027).
     */
    public JwtScopeResolver withEmbed(EmbedTokens tokens, AcessoDeIncorporacao access) {
        this.embed = tokens;
        this.embedAccess = access;
        return this;
    }

    /** Com a descoberta OIDC de cada emissor (busca o JWKS na primeira vez que o emissor aparece). */
    public JwtScopeResolver(List<String> issuers, String audience) {
        this(issuers, audience, issuer -> NimbusJwtDecoder.withIssuerLocation(issuer).build());
    }

    /** @param decoderFactory decodificador por emissor, sem os validadores (que este resolvedor acrescenta) */
    JwtScopeResolver(List<String> issuers, String audience, Function<String, JwtDecoder> decoderFactory) {
        this.issuers = Set.copyOf(issuers);
        this.audience = audience == null || audience.isBlank() ? null : audience;
        this.decoderFactory = decoderFactory;
    }

    @Override
    public Scope resolve(RequestContext request) {
        String auth = request.header("authorization").orElseThrow(UnauthenticatedException::new);
        if (!auth.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            throw new UnauthenticatedException();
        }
        String token = auth.substring(BEARER.length()).strip();
        // O emissor escolhe as chaves; a assinatura é conferida em seguida com as dele.
        String iss = unverifiedIssuer(token);
        if (EmbedTokens.ISSUER.equals(iss) && embed != null) {
            EmbedTokens.Claims c = embed.verify(token);
            embedAccess.check(request, c);
            return c.scope();
        }
        if (iss == null || !issuers.contains(iss)) {
            throw new UnauthenticatedException();
        }
        Jwt jwt;
        try {
            jwt = decoders.computeIfAbsent(iss, this::decoder).decode(token);
        } catch (JwtException | IllegalArgumentException | IllegalStateException e) {
            throw new UnauthenticatedException();
        }
        return scopeOf(jwt);
    }

    private JwtDecoder decoder(String issuer) {
        JwtDecoder d = decoderFactory.apply(issuer);
        if (d instanceof NimbusJwtDecoder nimbus) {
            List<OAuth2TokenValidator<Jwt>> v = new java.util.ArrayList<>();
            v.add(JwtValidators.createDefaultWithIssuer(issuer));
            if (audience != null) {
                v.add(new JwtClaimValidator<Collection<String>>("aud", aud -> aud != null && aud.contains(audience)));
            }
            nimbus.setJwtValidator(new DelegatingOAuth2TokenValidator<>(v));
        }
        return d;
    }

    static Scope scopeOf(Jwt jwt) {
        String tenant = jwt.getClaimAsString("tenant");
        String sub = jwt.getSubject();
        if (tenant == null || tenant.isBlank() || sub == null || sub.isBlank()) {
            throw new UnauthenticatedException();
        }
        Set<String> roles = new HashSet<>();
        if (jwt.getClaim("roles") instanceof Collection<?> c) {
            c.forEach(r -> roles.add(String.valueOf(r)));
        }
        Map<String, Object> attrs = new LinkedHashMap<>();
        if (jwt.getClaim("scope") instanceof Map<?, ?> m) {
            m.forEach((k, val) -> { if (val != null) attrs.put(String.valueOf(k), val); });
        }
        return new Scope(tenant, sub, roles, attrs);
    }

    /** O {@code iss} do conteúdo, ainda sem conferir a assinatura; só para escolher o emissor. */
    static String unverifiedIssuer(String token) {
        String[] partes = token.split("\\.");
        if (partes.length != 3) {
            return null;
        }
        try {
            JsonNode n = JSON.readTree(new String(Base64.getUrlDecoder().decode(partes[1]), StandardCharsets.UTF_8));
            return n.path("iss").isString() ? n.path("iss").asString() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
