package tech.integrall.archboard.server;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jwt.JWTClaimsSet;

/**
 * Emissor OIDC de teste: publica a descoberta e o JWKS num {@code HttpServer} local e assina tokens com a chave de
 * {@link JwtScopeResolverTest}. O servidor valida os tokens como faria com um provedor de verdade.
 */
final class EmissorDeTeste {

    private static final HttpServer HTTP;
    static final String ISS;

    static {
        try {
            HTTP = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        ISS = "http://127.0.0.1:" + HTTP.getAddress().getPort() + "/realms/teste";
        String jwks = new JWKSet(JwtScopeResolverTest.CHAVE.toPublicJWK()).toString();
        HTTP.createContext("/realms/teste/.well-known/openid-configuration", ex -> responder(ex,
                "{\"issuer\": \"" + ISS + "\", \"jwks_uri\": \"" + ISS + "/certs\", \"subject_types_supported\": [\"public\"]}"));
        HTTP.createContext("/realms/teste/certs", ex -> responder(ex, jwks));
        HTTP.setExecutor(null);
        HTTP.start();
    }

    private EmissorDeTeste() {
    }

    /** JWT do emissor de teste para o tenant, o usuário e os papéis. */
    static String bearer(String tenant, String usuario, List<String> papeis, Consumer<JWTClaimsSet.Builder> extra) {
        return "Bearer " + JwtScopeResolverTest.token(JwtScopeResolverTest.CHAVE, b -> {
            b.issuer(ISS).audience((String) null).subject(usuario).claim("tenant", tenant).claim("roles", papeis).claim("scope", null);
            extra.accept(b);
        });
    }

    private static void responder(com.sun.net.httpserver.HttpExchange ex, String corpo) throws IOException {
        byte[] b = corpo.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(200, b.length);
        ex.getResponseBody().write(b);
        ex.close();
    }
}
