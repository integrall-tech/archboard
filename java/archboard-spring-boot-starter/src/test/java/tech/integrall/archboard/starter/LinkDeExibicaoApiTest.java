package tech.integrall.archboard.starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tech.integrall.archboard.starter.ApiDeTeste.BASE;
import static tech.integrall.archboard.starter.ApiDeTeste.como;
import static tech.integrall.archboard.starter.ApiDeTeste.painel;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** ADR-024 pela API: gestão por quem publica, exibição só com o token, revogação imediata. */
class LinkDeExibicaoApiTest {

    private static final String PUB = "DASH_PUBLISHER";

    private interface Corpo {
        void run(MockMvc mvc) throws Exception;
    }

    private void comApi(Corpo c) {
        ApiDeTeste.runner().run(ctx -> {
            assertThat(ctx).hasNotFailed();
            c.run(MockMvcBuilders.webAppContextSetup(ctx).build());
        });
    }

    /** Painel publicado com um dataset estático; devolve {dashboardId, releaseId}. */
    private static String[] publicado(MockMvc mvc) throws Exception {
        mvc.perform(como(put(BASE + "/datasets/fixo.x"), "t1", "root", "PLATFORM_ADMIN")
                        .content("{\"name\": \"x\", \"type\": \"static\", \"scope\": {\"tenant\": \"required\"},"
                                + " \"definition\": {\"rows\": [{\"total\": 10}]}}"))
                .andExpect(status().isOk());
        String id = JsonPath.read(mvc.perform(como(post(BASE + "/dashboards"), "t1", "ana", PUB).content(painel("Telão", "fixo.x")))
                .andReturn().getResponse().getContentAsString(), "$.id");
        String release = JsonPath.read(mvc.perform(como(post(BASE + "/dashboards/" + id + "/releases"), "t1", "ana", PUB).content("{}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        return new String[] {id, release};
    }

    @Test
    void criarExibirComOTokenERevogar() {
        comApi(mvc -> {
            String[] p = publicado(mvc);
            String links = BASE + "/dashboards/" + p[0] + "/releases/" + p[1] + "/display-links";
            String criado = mvc.perform(como(post(links), "t1", "ana", PUB)
                            .content("{\"name\": \"TV da sala\", \"validityDays\": 30, \"attributes\": {\"vendedorId\": 42}}"))
                    .andExpect(status().isCreated()).andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.status").value("ACTIVE"))
                    .andExpect(jsonPath("$.attributes.vendedorId").value(42))
                    .andExpect(jsonPath("$.tokenHash").doesNotExist())
                    .andReturn().getResponse().getContentAsString();
            String token = JsonPath.read(criado, "$.token");
            String linkId = JsonPath.read(criado, "$.id");

            // A lista não traz o token.
            String lista = mvc.perform(como(get(links), "t1", "ana", PUB)).andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].name").value("TV da sala")).andReturn().getResponse().getContentAsString();
            assertThat(lista).doesNotContain(token);

            // Exibição só com o token: sem os cabeçalhos de escopo do hospedeiro.
            mvc.perform(get(BASE + "/display/release").header("Authorization", "Display " + token))
                    .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.id").value(p[1])).andExpect(jsonPath("$.document.name").value("Telão"));
            mvc.perform(post(BASE + "/display/data").header("Authorization", "Display " + token).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"widgetId\": \"w1\", \"dataset\": \"fixo.x\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.rows[0].total").value(10));

            // Parâmetros do visualizador no telão (ADR-024, adendo de 03/12/2026): os do tenant do link.
            mvc.perform(como(put(BASE + "/settings/blueprint.max-steps").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"value\": 50}"), "t1", "root", "DASH_ADMIN")).andExpect(status().isOk());
            mvc.perform(get(BASE + "/display/settings").header("Authorization", "Display " + token))
                    .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$['blueprint.max-steps']").value(50))
                    .andExpect(jsonPath("$['blueprint.enabled']").value(true))
                    .andExpect(jsonPath("$['editor.undo-steps']").doesNotExist());

            // Outra publicação pelo mesmo token: 403.
            mvc.perform(post(BASE + "/display/data").header("Authorization", "Display " + token).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"releaseId\": \"outra\", \"widgetId\": \"w1\", \"dataset\": \"fixo.x\"}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("display.link.other-release"));

            // Cenário: Token revogado.
            mvc.perform(como(delete(links + "/" + linkId), "t1", "ana", PUB)).andExpect(status().isNoContent());
            mvc.perform(post(BASE + "/display/data").header("Authorization", "Display " + token).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"widgetId\": \"w1\", \"dataset\": \"fixo.x\"}"))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("display.link.revoked"));
        });
    }

    @Test
    void semTokenOuComTokenDesconhecidoE401() {
        comApi(mvc -> {
            mvc.perform(get(BASE + "/display/release")).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("display.link.invalid"));
            mvc.perform(get(BASE + "/display/release").header("Authorization", "Bearer abc")).andExpect(status().isUnauthorized());
            mvc.perform(get(BASE + "/display/release").header("Authorization", "Display nao-existe"))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("display.link.invalid"));
            mvc.perform(get(BASE + "/display/settings")).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("display.link.invalid"));
            mvc.perform(get(BASE + "/display/settings").header("Authorization", "Display nao-existe"))
                    .andExpect(status().isUnauthorized());
        });
    }

    @Test
    void soQuemPublicaGereLinksEValidadeTemTeto() {
        comApi(mvc -> {
            String[] p = publicado(mvc);
            String links = BASE + "/dashboards/" + p[0] + "/releases/" + p[1] + "/display-links";
            mvc.perform(como(post(links), "t1", "vera", "DASH_VIEWER").content("{\"name\": \"TV\", \"validityDays\": 5}"))
                    .andExpect(status().isForbidden());
            mvc.perform(como(post(links), "t1", "ana", PUB).content("{\"name\": \"TV\", \"validityDays\": 91}"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("display.link.validity"))
                    .andExpect(jsonPath("$.max").value(90));
            // Outro tenant não enxerga a publicação.
            mvc.perform(como(post(links), "t2", "bia", PUB).content("{\"name\": \"TV\", \"validityDays\": 5}"))
                    .andExpect(status().isNotFound());
        });
    }
}
