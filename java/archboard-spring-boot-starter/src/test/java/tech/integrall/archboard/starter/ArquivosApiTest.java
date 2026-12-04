package tech.integrall.archboard.starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tech.integrall.archboard.starter.ApiDeTeste.BASE;
import static tech.integrall.archboard.starter.ApiDeTeste.como;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Repositório de arquivos pela API (add-templates-packages-server, A.1; RFC-003, seção 4). */
class ArquivosApiTest {

    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13};

    private interface Corpo {
        void run(MockMvc mvc) throws Exception;
    }

    private void comApi(Corpo c) {
        ApiDeTeste.runner().run(ctx -> {
            assertThat(ctx).hasNotFailed();
            c.run(MockMvcBuilders.webAppContextSetup(ctx).build());
        });
    }

    @Test
    void enviaLeComCabecalhosSegurosEApaga() {
        comApi(mvc -> {
            String criado = mvc.perform(como(post(BASE + "/assets").param("name", "logo.png"), "t1", "ana", "DASH_AUTHOR")
                            .contentType(MediaType.APPLICATION_OCTET_STREAM).content(PNG))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.mediaType").value("image/png"))
                    .andExpect(jsonPath("$.size").value(PNG.length))
                    .andReturn().getResponse().getContentAsString();
            String id = JsonPath.read(criado, "$.id");

            mvc.perform(como(get(BASE + "/assets/" + id), "t1", "caio", "DASH_VIEWER"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "image/png"))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(header().string("Content-Security-Policy", "default-src 'none'; sandbox"))
                    .andExpect(content().bytes(PNG));
            mvc.perform(como(get(BASE + "/assets"), "t1", "caio", "DASH_VIEWER"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(id));

            // Outro tenant não vê; leitor não apaga.
            mvc.perform(como(get(BASE + "/assets/" + id), "t2", "bia", "DASH_AUTHOR")).andExpect(status().isNotFound());
            mvc.perform(como(delete(BASE + "/assets/" + id), "t1", "caio", "DASH_VIEWER")).andExpect(status().isForbidden());
            mvc.perform(como(delete(BASE + "/assets/" + id), "t1", "ana", "DASH_AUTHOR")).andExpect(status().isNoContent());
            mvc.perform(como(get(BASE + "/assets/" + id), "t1", "ana", "DASH_AUTHOR")).andExpect(status().isNotFound());
        });
    }

    // Telão por link (ADR-024): só a imagem que a publicação mostra sai com o token do link.
    @Test
    void telaoPorLinkLeSoAsImagensDaPublicacao() {
        comApi(mvc -> {
            String pub = "DASH_PUBLISHER";
            String logo = JsonPath.read(mvc.perform(como(post(BASE + "/assets").param("name", "logo.png"), "t1", "ana", pub)
                    .contentType(MediaType.APPLICATION_OCTET_STREAM).content(PNG)).andReturn().getResponse().getContentAsString(), "$.id");
            String outro = JsonPath.read(mvc.perform(como(post(BASE + "/assets").param("name", "outro.png"), "t1", "ana", pub)
                    .contentType(MediaType.APPLICATION_OCTET_STREAM).content(PNG)).andReturn().getResponse().getContentAsString(), "$.id");
            String doc = "{\"schemaVersion\": 1, \"name\": \"Telão\","
                    + " \"layout\": {\"mode\": \"grid\", \"columns\": 24, \"rowHeight\": 16, \"gap\": 8, \"breakpoints\": {}},"
                    + " \"widgets\": [{\"id\": \"w1\", \"type\": \"image\", \"typeVersion\": 1,"
                    + " \"placement\": {\"lg\": {\"x\": 0, \"y\": 0, \"w\": 6, \"h\": 3}}, \"props\": {\"asset\": \"" + logo + "\"}}]}";
            String id = JsonPath.read(mvc.perform(como(post(BASE + "/dashboards"), "t1", "ana", pub).content(doc))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
            String release = JsonPath.read(mvc.perform(como(post(BASE + "/dashboards/" + id + "/releases"), "t1", "ana", pub).content("{}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
            String token = JsonPath.read(mvc.perform(como(post(BASE + "/dashboards/" + id + "/releases/" + release + "/display-links"),
                    "t1", "ana", pub).content("{\"name\": \"TV\", \"validityDays\": 1}")).andReturn().getResponse().getContentAsString(), "$.token");

            mvc.perform(get(BASE + "/display/assets/" + logo).header("Authorization", "Display " + token))
                    .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff")).andExpect(content().bytes(PNG));
            mvc.perform(get(BASE + "/display/assets/" + outro).header("Authorization", "Display " + token))
                    .andExpect(status().isNotFound());
            mvc.perform(get(BASE + "/display/assets/" + logo)).andExpect(status().isUnauthorized());
        });
    }

    // Spec packaging, cenário "SVG recusado".
    @Test
    void svgRecusadoCom415() {
        comApi(mvc -> mvc.perform(como(post(BASE + "/assets").param("name", "logo.png"), "t1", "ana", "DASH_AUTHOR")
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .content("<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("asset.type.not-allowed")));
    }

    @Test
    void acimaDoLimiteDaInstalacaoCom413() {
        ApiDeTeste.runner().withPropertyValues("archboard.assets.max-size=10B").run(ctx -> {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(ctx).build();
            mvc.perform(como(post(BASE + "/assets").param("name", "logo.png"), "t1", "ana", "DASH_AUTHOR")
                            .contentType(MediaType.APPLICATION_OCTET_STREAM).content(PNG))
                    .andExpect(status().isContentTooLarge())
                    .andExpect(jsonPath("$.code").value("asset.too-large"));
        });
    }

    @Test
    void lojaDeDiscoOuS3AindaNaoExiste() {
        ApiDeTeste.runner().withPropertyValues("archboard.assets.store=s3").run(ctx ->
                assertThat(ctx).hasFailed().getFailure().hasStackTraceContaining("assets.store.unavailable"));
    }
}
