package tech.integrall.archboard.server;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.function.Consumer;
import com.nimbusds.jwt.JWTClaimsSet;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * E2E do modo serviço com tokens de dois tenants (add-templates-packages-server, E.5): o archboard-server no ar, com
 * Postgres, JWT validado pelo JWKS do emissor, aplicação web e incorporação, por HTTP de verdade.
 */
@SpringBootTest(classes = ArchBoardServerApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ServidorE2ETest {

    static final JsonMapper JSON = JsonMapper.builder().build();
    static final HttpClient HTTP = HttpClient.newHttpClient();
    static final String API = "/api/archboard/v1";

    @DynamicPropertySource
    static void configuracao(DynamicPropertyRegistry r) {
        ServidorDeTeste.propriedades(r);
    }

    @Autowired
    Environment env;

    record R(int status, java.net.http.HttpHeaders headers, String corpo) {
        JsonNode json() {
            return JSON.readTree(corpo);
        }
    }

    R chamar(String metodo, String caminho, String auth, String corpo) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + env.getProperty("local.server.port") + caminho))
                .method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(corpo));
        if (auth != null) {
            b.header("Authorization", auth);
        }
        if (corpo != null) {
            b.header("Content-Type", "application/json");
        }
        HttpResponse<String> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
        return new R(r.statusCode(), r.headers(), r.body());
    }

    static String jwt(String tenant, String usuario, List<String> papeis) {
        return EmissorDeTeste.bearer(tenant, usuario, papeis, b -> { });
    }

    static String jwt(String tenant, String usuario, List<String> papeis, Consumer<JWTClaimsSet.Builder> extra) {
        return EmissorDeTeste.bearer(tenant, usuario, papeis, extra);
    }

    String publicar(String auth, String nome) throws Exception {
        String painel = "{\"schemaVersion\": 1, \"name\": \"" + nome + "\", \"layout\": {\"mode\": \"grid\", \"columns\": 24,"
                + " \"rowHeight\": 16, \"gap\": 8, \"breakpoints\": {}}, \"widgets\": []}";
        String id = chamar("POST", API + "/dashboards", auth, painel).json().path("id").asString();
        R r = chamar("POST", API + "/dashboards/" + id + "/releases", auth, "{\"targets\": [{\"role\": \"DASH_VIEWER\"}]}");
        assertThat(r.status()).isEqualTo(201);
        return r.json().path("id").asString();
    }

    @Test
    void doisTenantsIsoladosEIncorporacaoPresaAoAlvo() throws Exception {
        String norte = jwt("norte", "gil", List.of("DASH_PUBLISHER", "DASH_VIEWER", "DASH_ADMIN"));
        String leitorNorte = jwt("norte", "ana", List.of("DASH_VIEWER"));
        String sul = jwt("sul", "gina", List.of("DASH_PUBLISHER", "DASH_VIEWER"));
        String doNorte = publicar(norte, "Vendas do norte");
        String doSul = publicar(sul, "Vendas do sul");

        // Isolamento: o sul não abre a publicação do norte, nem pelo id.
        assertThat(chamar("GET", API + "/releases/" + doNorte, sul, null).status()).isEqualTo(404);
        assertThat(chamar("GET", API + "/releases/" + doSul, sul, null).status()).isEqualTo(200);

        // Incorporação: o leitor do norte pede o token; ele abre só a publicação do norte.
        R emitido = chamar("POST", API + "/embed/tokens", leitorNorte, "{\"releaseId\": \"" + doNorte + "\"}");
        assertThat(emitido.status()).isEqualTo(200);
        String embed = "Bearer " + emitido.json().path("token").asString();
        assertThat(emitido.json().path("url").asString()).startsWith("/embed?tenant=norte#t=");
        assertThat(chamar("GET", API + "/releases/" + doNorte, embed, null).status()).isEqualTo(200);
        assertThat(chamar("GET", API + "/releases/" + doSul, embed, null).status()).isEqualTo(403);
        assertThat(chamar("GET", API + "/dashboards", embed, null).status()).isEqualTo(403);
        // O leitor do norte não pede token da publicação do sul.
        assertThat(chamar("POST", API + "/embed/tokens", leitorNorte, "{\"releaseId\": \"" + doSul + "\"}").status()).isEqualTo(404);

        // A página de incorporação abre em iframe só nas origens do tenant.
        assertThat(chamar("GET", "/embed?tenant=norte", null, null).headers().firstValue("Content-Security-Policy"))
                .contains("frame-ancestors 'none'");
        assertThat(chamar("PUT", API + "/settings/embed.allowed-origins", norte, "{\"value\": [\"https://vendax.exemplo.com\"]}").status())
                .isEqualTo(200);
        R pagina = chamar("GET", "/embed?tenant=norte", null, null);
        assertThat(pagina.headers().firstValue("Content-Security-Policy")).contains("frame-ancestors https://vendax.exemplo.com");
        assertThat(pagina.corpo()).contains("data-pagina=\"embed\"");
        assertThat(chamar("GET", "/embed?tenant=sul", null, null).headers().firstValue("Content-Security-Policy"))
                .contains("frame-ancestors 'none'");
    }

    @Test
    void tokensQueNaoConferemSao401() throws Exception {
        assertThat(chamar("GET", API + "/dashboards", jwt("norte", "gil", List.of("DASH_VIEWER"),
                b -> b.expirationTime(Date.from(Instant.now().minusSeconds(600)))), null).status()).isEqualTo(401);
        assertThat(chamar("GET", API + "/dashboards", jwt("norte", "gil", List.of("DASH_VIEWER"),
                b -> b.issuer("https://outro.exemplo.com")), null).status()).isEqualTo(401);
        assertThat(chamar("GET", API + "/dashboards", jwt("norte", "gil", List.of("DASH_VIEWER"),
                b -> b.claim("tenant", null)), null).status()).isEqualTo(401);
    }

    @Test
    void aplicacaoWebSaudeEConfiguracao() throws Exception {
        R inicio = chamar("GET", "/", null, null);
        assertThat(inicio.status()).isEqualTo(200);
        assertThat(inicio.headers().firstValue("X-Frame-Options")).contains("DENY");
        R cfg = chamar("GET", "/config.json", null, null);
        assertThat(cfg.json().path("oidc").path("clientId").asString()).isEqualTo("archboard-web");
        assertThat(cfg.json().path("apiBaseUrl").asString()).isEqualTo(API);
        assertThat(chamar("GET", "/actuator/health", null, null).corpo()).contains("\"UP\"");
        assertThat(chamar("GET", "/actuator/env", null, null).status()).isEqualTo(404);
    }
}
