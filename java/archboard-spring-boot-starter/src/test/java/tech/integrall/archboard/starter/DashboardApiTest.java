package tech.integrall.archboard.starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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

/** Tarefa 6.1: painéis, versões e publicações pela API, com os cenários da spec dashboard-model. */
class DashboardApiTest {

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

    private static void datasetFixo(MockMvc mvc, String tenant) throws Exception {
        mvc.perform(como(put(BASE + "/datasets/fixo.x"), tenant, "root", "PLATFORM_ADMIN")
                        .content("{\"name\": \"x\", \"type\": \"static\", \"scope\": {\"tenant\": \"required\"},"
                                + " \"definition\": {\"rows\": []}}"))
                .andExpect(status().isOk());
    }

    private static String criar(MockMvc mvc, String tenant, String nome) throws Exception {
        String body = mvc.perform(como(post(BASE + "/dashboards"), tenant, "ana", PUB).content(painel(nome, "fixo.x")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    // Cenário: Painel válido é gravado — identificador e data de alteração.
    @Test
    void criaLeEGravaPreservandoCamposDesconhecidos() {
        comApi(mvc -> {
            mvc.perform(como(post(BASE + "/dashboards"), "t1", "ana", PUB).content(painel("Vendas", "fixo.x")))
                    .andExpect(status().isCreated())
                    .andExpect(header().string("Location", org.hamcrest.Matchers.startsWith("dashboards/")))
                    .andExpect(jsonPath("$.id").isString())
                    .andExpect(jsonPath("$.updatedAt").isString())
                    .andExpect(jsonPath("$.document.x-extra.manter").value(true));
            String id = criar(mvc, "t1", "Comercial");
            mvc.perform(como(put(BASE + "/dashboards/" + id), "t1", "ana", PUB).content(painel("Comercial 2", "fixo.x")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Comercial 2"));
            mvc.perform(como(get(BASE + "/dashboards"), "t1", "ana", PUB))
                    .andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].document").doesNotExist());
        });
    }

    // Cenário: Painel inválido é recusado — 422 com o caminho JSON.
    @Test
    void painelInvalidoResponde422ComOCaminho() {
        comApi(mvc -> mvc.perform(como(post(BASE + "/dashboards"), "t1", "ana", PUB)
                        .content(painel("Vendas", "fixo.x").replace("\"type\": \"kpi-card\", ", "")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("dashboard.invalid"))
                .andExpect(jsonPath("$.violations[0].path").value("$.widgets[0].type"))
                .andExpect(jsonPath("$.violations[0].code").value("required")));
    }

    // Cenário: Painel de outro tenant não é encontrado.
    @Test
    void painelDeOutroTenantResponde404() {
        comApi(mvc -> {
            String id = criar(mvc, "t1", "Vendas");
            mvc.perform(como(get(BASE + "/dashboards/" + id), "t2", "bia", PUB))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("resource.not-found"));
        });
    }

    @Test
    void versoesCriarListarLerERestaurar() {
        comApi(mvc -> {
            String id = criar(mvc, "t1", "Vendas");
            mvc.perform(como(post(BASE + "/dashboards/" + id + "/versions"), "t1", "ana", PUB).content("{\"label\": \"v1\"}"))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.number").value(1));
            mvc.perform(como(put(BASE + "/dashboards/" + id), "t1", "ana", PUB).content(painel("Mudou", "fixo.x")));
            mvc.perform(como(get(BASE + "/dashboards/" + id + "/versions"), "t1", "ana", PUB))
                    .andExpect(jsonPath("$[0].label").value("v1")).andExpect(jsonPath("$[0].document").doesNotExist());
            mvc.perform(como(get(BASE + "/dashboards/" + id + "/versions/1"), "t1", "ana", PUB))
                    .andExpect(jsonPath("$.document.name").value("Vendas"));
            mvc.perform(como(post(BASE + "/dashboards/" + id + "/versions/1/restore"), "t1", "ana", PUB))
                    .andExpect(jsonPath("$.name").value("Vendas"));
            mvc.perform(como(get(BASE + "/dashboards/" + id + "/versions/abc"), "t1", "ana", PUB))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("request.invalid"));
        });
    }

    // Cenário: Edição não altera o que está publicado.
    @Test
    void publicarLerNoSlotEditarEReverter() {
        comApi(mvc -> {
            datasetFixo(mvc, "t1");
            String id = criar(mvc, "t1", "Vendas");
            String r1 = JsonPath.read(mvc.perform(como(post(BASE + "/dashboards/" + id + "/releases"), "t1", "ana", PUB)
                            .content("{\"targets\": [{\"slot\": \"home\", \"role\": \"DASH_VIEWER\"}]}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");

            mvc.perform(como(put(BASE + "/dashboards/" + id), "t1", "ana", PUB).content(painel("Rascunho novo", "fixo.x")));
            mvc.perform(como(get(BASE + "/releases/" + r1), "t1", "vera", "DASH_VIEWER"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.document.name").value("Vendas"));
            mvc.perform(como(get(BASE + "/releases").param("slot", "home"), "t1", "vera", "DASH_VIEWER"))
                    .andExpect(jsonPath("$.id").value(r1));
            mvc.perform(como(get(BASE + "/releases").param("slot", "outro"), "t1", "vera", "DASH_VIEWER"))
                    .andExpect(status().isNotFound());

            String r2 = JsonPath.read(mvc.perform(como(post(BASE + "/dashboards/" + id + "/releases"), "t1", "ana", PUB))
                    .andReturn().getResponse().getContentAsString(), "$.id");
            mvc.perform(como(post(BASE + "/dashboards/" + id + "/releases/" + r1 + "/revert"), "t1", "ana", PUB))
                    .andExpect(jsonPath("$.activeReleaseId").value(r1));
            mvc.perform(como(get(BASE + "/dashboards/" + id + "/releases"), "t1", "ana", PUB))
                    .andExpect(jsonPath("$[0].id").value(r2)).andExpect(jsonPath("$[1].id").value(r1));
        });
    }

    // Cenário (data-access): publicação recusada quando o dataset não existe; a mensagem nomeia o dataset.
    @Test
    void publicacaoComDatasetInexistenteResponde422NomeandoODataset() {
        comApi(mvc -> {
            String id = criar(mvc, "t1", "Vendas");
            mvc.perform(como(post(BASE + "/dashboards/" + id + "/releases"), "t1", "ana", PUB))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("dashboard.publication.rejected"))
                    .andExpect(jsonPath("$.dataset").value("fixo.x"))
                    .andExpect(jsonPath("$.violations[0].code").value("dashboard.dataset.unknown"));
        });
    }

    @Test
    void autorNaoPublicaEVisualizadorNaoEdita() {
        comApi(mvc -> {
            String id = criar(mvc, "t1", "Vendas");
            mvc.perform(como(post(BASE + "/dashboards/" + id + "/releases"), "t1", "abel", "DASH_AUTHOR"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("permission.denied"));
            mvc.perform(como(put(BASE + "/dashboards/" + id), "t1", "vera", "DASH_VIEWER").content(painel("x", "fixo.x")))
                    .andExpect(status().isForbidden());
        });
    }

    @Test
    void duplicarEExcluir() {
        comApi(mvc -> {
            String id = criar(mvc, "t1", "Vendas");
            mvc.perform(como(post(BASE + "/dashboards/" + id + "/duplicate"), "t1", "ana", PUB).content("{\"name\": \"Cópia\"}"))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Cópia"));
            mvc.perform(como(post(BASE + "/dashboards/" + id + "/duplicate"), "t1", "ana", PUB).content("{}"))
                    .andExpect(status().isBadRequest());
            mvc.perform(como(delete(BASE + "/dashboards/" + id), "t1", "ana", PUB)).andExpect(status().isNoContent());
            mvc.perform(como(get(BASE + "/dashboards/" + id), "t1", "ana", PUB)).andExpect(status().isNotFound());
        });
    }
}
