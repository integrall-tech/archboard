package tech.integrall.archboard.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import tech.integrall.archboard.core.erro.UnauthenticatedException;
import tech.integrall.archboard.core.escopo.RequestContext;
import tech.integrall.archboard.core.escopo.Scope;

/** Escopo pelo JWT (ADR-027, itens 1 e 2; spec packaging, "Modo serviço com identidade por token"). */
class JwtScopeResolverTest {

    static final String ISS = "https://login.exemplo.com/realms/integrall";
    static final RSAKey CHAVE = gerar();
    static final RSAKey OUTRA = gerar();

    static RSAKey gerar() {
        try {
            return new RSAKeyGenerator(2048).keyID("k-" + System.nanoTime()).generate();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String token(RSAKey chave, Consumer<JWTClaimsSet.Builder> claims) {
        JWTClaimsSet.Builder b = new JWTClaimsSet.Builder().issuer(ISS).subject("ana").audience("archboard")
                .claim("tenant", "t1").claim("roles", List.of("DASH_AUTHOR", "DASH_VIEWER"))
                .claim("scope", Map.of("vendedorId", 42, "filial", "Londrina"))
                .issueTime(new Date()).expirationTime(Date.from(Instant.now().plusSeconds(300)));
        claims.accept(b);
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(chave.getKeyID()).build(), b.build());
            jwt.sign(new RSASSASigner(chave));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static RequestContext comToken(String token) {
        return new RequestContext("GET", "/api/archboard/v1/dashboards", Map.of("authorization", List.of("Bearer " + token)), null);
    }

    final JwtScopeResolver resolver = new JwtScopeResolver(List.of(ISS), "archboard", iss -> {
        try {
            return NimbusJwtDecoder.withPublicKey(CHAVE.toRSAPublicKey()).build();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    });

    @Test
    void claimsViramOEscopo() {
        Scope s = resolver.resolve(comToken(token(CHAVE, b -> { })));
        assertThat(s.tenantId()).isEqualTo("t1");
        assertThat(s.userId()).isEqualTo("ana");
        assertThat(s.roles()).containsExactlyInAnyOrder("DASH_AUTHOR", "DASH_VIEWER");
        assertThat(s.attributes()).containsEntry("filial", "Londrina").containsKey("vendedorId");
        // O "scope" texto do OAuth não vira atributo.
        assertThat(resolver.resolve(comToken(token(CHAVE, b -> b.claim("scope", "openid profile")))).attributes()).isEmpty();
    }

    // Cenário "Token de emissor desconhecido": 401.
    @Test
    void tudoQueNaoConfereE401() {
        assertThat(recusa(token(CHAVE, b -> b.issuer("https://outro.exemplo.com")))).isTrue();
        assertThat(recusa(token(OUTRA, b -> { }))).as("assinatura com outra chave").isTrue();
        assertThat(recusa(token(CHAVE, b -> b.expirationTime(Date.from(Instant.now().minusSeconds(600)))))).as("vencido").isTrue();
        assertThat(recusa(token(CHAVE, b -> b.audience("outro-sistema")))).as("público").isTrue();
        assertThat(recusa(token(CHAVE, b -> b.claim("tenant", null)))).as("sem tenant").isTrue();
        assertThat(recusa(token(CHAVE, b -> b.subject(null)))).as("sem sub").isTrue();
        assertThat(recusa("não.é.jwt")).isTrue();
        assertThatThrownBy(() -> resolver.resolve(new RequestContext("GET", "/", Map.of(), null))).isInstanceOf(UnauthenticatedException.class);
        assertThatThrownBy(() -> resolver.resolve(new RequestContext("GET", "/", Map.of("authorization", List.of("Basic YTpi")), null)))
                .isInstanceOf(UnauthenticatedException.class);
    }

    @Test
    void semEmissoresNenhumTokenEAceito() {
        JwtScopeResolver vazio = new JwtScopeResolver(List.of(), null);
        assertThatThrownBy(() -> vazio.resolve(comToken(token(CHAVE, b -> { })))).isInstanceOf(UnauthenticatedException.class);
    }

    // O caminho real: descoberta OIDC do emissor e JWKS publicado por ele.
    @Test
    void descobertaOidcEJwks() throws Exception {
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String base = "http://127.0.0.1:" + http.getAddress().getPort() + "/realms/integrall";
        String jwks = new JWKSet(CHAVE.toPublicJWK()).toString();
        http.createContext("/realms/integrall/.well-known/openid-configuration", ex -> responder(ex,
                "{\"issuer\": \"" + base + "\", \"jwks_uri\": \"" + base + "/certs\", \"subject_types_supported\": [\"public\"]}"));
        http.createContext("/realms/integrall/certs", ex -> responder(ex, jwks));
        http.start();
        try {
            JwtScopeResolver real = new JwtScopeResolver(List.of(base), null);
            Scope s = real.resolve(comToken(token(CHAVE, b -> b.issuer(base))));
            assertThat(s.tenantId()).isEqualTo("t1");
            assertThatThrownBy(() -> real.resolve(comToken(token(OUTRA, b -> b.issuer(base))))).isInstanceOf(UnauthenticatedException.class);
        } finally {
            http.stop(0);
        }
    }

    private boolean recusa(String token) {
        try {
            resolver.resolve(comToken(token));
            return false;
        } catch (UnauthenticatedException e) {
            return true;
        }
    }

    private static void responder(com.sun.net.httpserver.HttpExchange ex, String corpo) throws java.io.IOException {
        byte[] b = corpo.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(200, b.length);
        ex.getResponseBody().write(b);
        ex.close();
    }
}
