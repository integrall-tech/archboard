package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Suíte de API comum aos dois modos (spec packaging, "Mesma API nos dois modos"; add-templates-packages-server, E.4):
 * os mesmos testes, por HTTP de verdade, contra a aplicação de exemplo embarcada e contra o {@code archboard-server}.
 * Cada modo informa a URL e como autenticar um perfil; a suíte não sabe se o token é fixo ou um JWT.
 *
 * <p>Os testes criam recursos com nomes únicos e conferem presença, e não contagem: rodam sobre um banco já usado.
 */
public abstract class ApiSuiteContract {

    /** Perfis da suíte: dois tenants; no primeiro, quem publica e quem só vê. */
    public enum Perfil {
        /** Tenant A, publica painéis (DASH_PUBLISHER) e vê publicações. */
        PUBLICADOR_A,
        /** Tenant A, só vê publicações (DASH_VIEWER). */
        LEITOR_A,
        /** Tenant B, publica painéis. */
        PUBLICADOR_B
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13};

    /** Raiz da aplicação, sem barra no fim (ex.: {@code http://localhost:8080}). */
    protected abstract String baseUrl();

    /** Valor do cabeçalho {@code Authorization} do perfil. */
    protected abstract String authorization(Perfil perfil);

    /** Prefixo da API ({@code archboard.api-path}). */
    protected String apiPath() {
        return "/api/archboard/v1";
    }

    protected record Resposta(int status, String contentType, byte[] corpo) {
        JsonNode json() {
            return JSON.readTree(corpo);
        }
    }

    protected Resposta chamar(String metodo, String caminho, Perfil perfil, String contentType, byte[] corpo) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(baseUrl() + apiPath() + caminho))
                .method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(corpo));
        if (perfil != null) {
            b.header("Authorization", authorization(perfil));
        }
        if (contentType != null) {
            b.header("Content-Type", contentType);
        }
        try {
            HttpResponse<byte[]> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
            return new Resposta(r.statusCode(), r.headers().firstValue("Content-Type").orElse(""), r.body());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    protected Resposta json(String metodo, String caminho, Perfil perfil, String corpo) {
        return chamar(metodo, caminho, perfil, corpo == null ? null : "application/json",
                corpo == null ? null : corpo.getBytes(StandardCharsets.UTF_8));
    }

    protected static String painel(String nome) {
        return "{\"schemaVersion\": 1, \"name\": \"" + nome + "\", \"layout\": {\"mode\": \"grid\", \"columns\": 24, \"rowHeight\": 16,"
                + " \"gap\": 8, \"breakpoints\": {}}, \"widgets\": []}";
    }

    // ---------------------------------------------------------------------------------------------

    @Test
    void semAutenticacaoE401EmProblemJson() {
        Resposta r = json("GET", "/dashboards", null, null);
        assertThat(r.status()).isEqualTo(401);
        assertThat(r.contentType()).startsWith("application/problem+json");
        assertThat(r.json().path("code").asString()).isEqualTo("scope.unauthenticated");
    }

    @Test
    void escopoDeQuemChama() {
        Resposta r = json("GET", "/me", Perfil.PUBLICADOR_A, null);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.json().path("roles").toString()).contains("DASH_PUBLISHER");
        Resposta b = json("GET", "/me", Perfil.PUBLICADOR_B, null);
        assertThat(b.json().path("tenantId").asString()).isNotEqualTo(r.json().path("tenantId").asString());
    }

    @Test
    void painelPublicadoEIsoladoPorTenant() {
        String nome = "Suíte " + UUID.randomUUID();
        Resposta criado = json("POST", "/dashboards", Perfil.PUBLICADOR_A, painel(nome));
        assertThat(criado.status()).isEqualTo(201);
        String id = criado.json().path("id").asString();
        assertThat(json("GET", "/dashboards/" + id, Perfil.PUBLICADOR_A, null).status()).isEqualTo(200);
        assertThat(json("GET", "/dashboards", Perfil.PUBLICADOR_A, null).json().toString()).contains(nome);

        // Outro tenant não vê nem pelo id.
        assertThat(json("GET", "/dashboards", Perfil.PUBLICADOR_B, null).json().toString()).doesNotContain(nome);
        assertThat(json("GET", "/dashboards/" + id, Perfil.PUBLICADOR_B, null).status()).isEqualTo(404);

        Resposta publicada = json("POST", "/dashboards/" + id + "/releases", Perfil.PUBLICADOR_A,
                "{\"targets\": [{\"role\": \"DASH_VIEWER\"}]}");
        assertThat(publicada.status()).isEqualTo(201);
        String release = publicada.json().path("id").asString();
        // Quem só vê abre a publicação, mas não o rascunho.
        assertThat(json("GET", "/releases/" + release, Perfil.LEITOR_A, null).status()).isEqualTo(200);
        assertThat(json("GET", "/dashboards/" + id, Perfil.LEITOR_A, null).status()).isIn(403, 404);
        assertThat(json("GET", "/releases/" + release, Perfil.PUBLICADOR_B, null).status()).isEqualTo(404);
    }

    @Test
    void leitorNaoGrava() {
        assertThat(json("POST", "/dashboards", Perfil.LEITOR_A, painel("Não deve gravar")).status()).isEqualTo(403);
    }

    @Test
    void parametrosDoVisualizador() {
        Resposta r = json("GET", "/settings/viewer", Perfil.LEITOR_A, null);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.json().has("blueprint.enabled")).isTrue();
    }

    @Test
    void arquivoDoTenantNaoVazaParaOutro() {
        Resposta enviado = chamar("POST", "/assets?name=logo.png", Perfil.PUBLICADOR_A, "application/octet-stream", PNG);
        assertThat(enviado.status()).isEqualTo(201);
        String id = enviado.json().path("id").asString();
        Resposta lido = chamar("GET", "/assets/" + id, Perfil.LEITOR_A, null, null);
        assertThat(lido.status()).isEqualTo(200);
        assertThat(lido.corpo()).isEqualTo(PNG);
        assertThat(chamar("GET", "/assets/" + id, Perfil.PUBLICADOR_B, null, null).status()).isEqualTo(404);
        Resposta svg = chamar("POST", "/assets?name=x.png", Perfil.PUBLICADOR_A, "application/octet-stream",
                "<svg xmlns=\"http://www.w3.org/2000/svg\"/>".getBytes(StandardCharsets.UTF_8));
        assertThat(svg.status()).isEqualTo(415);
    }

    /** Agenda de envio (ADR-031): disponível com as interfaces do hospedeiro; sem elas, 501 com código estável. */
    @Test
    void agendaRespondeOuDizQueEstaIndisponivel() {
        Resposta r = json("GET", "/schedules/options", Perfil.PUBLICADOR_A, null);
        if (r.status() == 501) {
            assertThat(r.json().path("code").asString()).isEqualTo("schedule.unavailable");
            assertThat(json("GET", "/settings/effective", Perfil.PUBLICADOR_A, null).json().path("schedule.enabled").asBoolean())
                    .isFalse();
            return;
        }
        assertThat(r.status()).isIn(200, 403);
        if (r.status() == 200) {
            assertThat(json("GET", "/schedules/options", Perfil.LEITOR_A, null).status()).isEqualTo(403);
        }
    }

    @Test
    void galeriaDeTemplatesResponde() {
        Resposta r = json("GET", "/templates", Perfil.PUBLICADOR_A, null);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.json().isArray()).isTrue();
        assertThat(json("GET", "/templates", Perfil.LEITOR_A, null).status()).isEqualTo(403);
    }
}
