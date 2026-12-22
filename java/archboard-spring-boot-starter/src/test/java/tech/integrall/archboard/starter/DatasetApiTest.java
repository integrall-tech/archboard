package tech.integrall.archboard.starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tech.integrall.archboard.starter.ApiDeTeste.BASE;
import static tech.integrall.archboard.starter.ApiDeTeste.como;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Tarefa 6.2: datasets e conexões pela API. */
class DatasetApiTest {

    private static final String ESTATICO = "{\"name\": \"Metas\", \"type\": \"static\", \"scope\": {\"tenant\": \"required\"},"
            + " \"params\": [{\"name\": \"mes\", \"type\": \"string\"}],"
            + " \"definition\": {\"rows\": [{\"equipe\": \"Norte\"}]}}";

    private interface Corpo {
        void run(MockMvc mvc) throws Exception;
    }

    private void comApi(Corpo c, String... props) {
        ApiDeTeste.runner().withPropertyValues(props).run(ctx -> {
            assertThat(ctx).hasNotFailed();
            c.run(MockMvcBuilders.webAppContextSetup(ctx).build());
        });
    }

    // Cenários (configuration): Padrão da plataforma e Plataforma cria no tenant.
    @Test
    void comAuthoringPlatformSoAPlataformaGrava() {
        comApi(mvc -> {
            mvc.perform(como(put(BASE + "/datasets/metas.fixas"), "t1", "dora", "DATASET_ADMIN").content(ESTATICO))
                    .andExpect(status().isForbidden());
            mvc.perform(como(put(BASE + "/datasets/metas.fixas"), "t1", "root", "PLATFORM_ADMIN").content(ESTATICO))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.origin").value("TENANT"));
        });
    }

    @Test
    void autorVeOContratoMasNaoADefinicao() {
        comApi(mvc -> {
            mvc.perform(como(put(BASE + "/datasets/metas.fixas"), "t1", "root", "PLATFORM_ADMIN").content(ESTATICO));
            mvc.perform(como(get(BASE + "/datasets"), "t1", "abel", "DASH_AUTHOR"))
                    .andExpect(jsonPath("$[0].key").value("metas.fixas"))
                    .andExpect(jsonPath("$[0].params[0].name").value("mes"))
                    .andExpect(jsonPath("$[0].document").doesNotExist());
            mvc.perform(como(get(BASE + "/datasets/metas.fixas"), "t1", "root", "PLATFORM_ADMIN"))
                    .andExpect(jsonPath("$.document.definition.rows[0].equipe").value("Norte"));
            mvc.perform(como(get(BASE + "/datasets/metas.fixas"), "t2", "bia", "DASH_AUTHOR"))
                    .andExpect(status().isNotFound());
        });
    }

    @Test
    void chaveDoCorpoPrecisaSerADoCaminhoEDefinicaoInvalidaResponde422() {
        comApi(mvc -> {
            mvc.perform(como(put(BASE + "/datasets/metas.fixas"), "t1", "root", "PLATFORM_ADMIN")
                    .content(ESTATICO.replace("{\"name\"", "{\"key\": \"outra\", \"name\"")))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("data.request.invalid"));
            mvc.perform(como(put(BASE + "/datasets/metas.fixas"), "t1", "root", "PLATFORM_ADMIN")
                    .content(ESTATICO.replace("\"required\"", "\"global\"")))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("dataset.invalid"))
                    .andExpect(jsonPath("$.violations[0].path").value("$.scope.tenant"));
        });
    }

    // Cenário (data-access): Opções no catálogo.
    @Test
    void catalogoDevolveAsOpcoesDoParametro() {
        comApi(mvc -> {
            mvc.perform(como(put(BASE + "/datasets/metas.fixas"), "t1", "root", "PLATFORM_ADMIN")
                    .content(ESTATICO.replace("{\"name\": \"mes\", \"type\": \"string\"}",
                            "{\"name\": \"dimensoes\", \"type\": \"stringList\", \"options\": [{\"value\": \"cidade\","
                                    + " \"label\": \"Cidade\"}, {\"value\": \"supervisor\", \"label\": \"Supervisor\"}]}")))
                    .andExpect(status().isOk());
            mvc.perform(como(get(BASE + "/datasets"), "t1", "abel", "DASH_AUTHOR"))
                    .andExpect(jsonPath("$[0].params[0].type").value("stringList"))
                    .andExpect(jsonPath("$[0].params[0].options[0].value").value("cidade"))
                    .andExpect(jsonPath("$[0].params[0].options[1].label").value("Supervisor"));
        });
    }

    // Cenário: Chave da plataforma usada pelo tenant — 409.
    @Test
    void datasetDaPlataformaEChaveReservada() {
        comApi(mvc -> {
            mvc.perform(como(put(BASE + "/platform/datasets/ibge.ufs"), "t1", "root", "PLATFORM_ADMIN")
                    .content(ESTATICO.replace("\"required\"", "\"global\""))).andExpect(status().isOk());
            mvc.perform(como(put(BASE + "/datasets/ibge.ufs"), "t1", "root", "PLATFORM_ADMIN").content(ESTATICO))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("dataset.key.taken"));
            mvc.perform(como(put(BASE + "/platform/datasets/ibge.ufs"), "t1", "dora", "DASH_ADMIN")
                    .content(ESTATICO.replace("\"required\"", "\"global\""))).andExpect(status().isForbidden());
        });
    }

    @Test
    void excluirEInvalidarCache() {
        comApi(mvc -> {
            mvc.perform(como(put(BASE + "/datasets/metas.fixas"), "t1", "root", "PLATFORM_ADMIN").content(ESTATICO));
            mvc.perform(como(post(BASE + "/datasets/metas.fixas/cache/invalidate"), "t1", "root", "PLATFORM_ADMIN"))
                    .andExpect(status().isNoContent());
            mvc.perform(como(post(BASE + "/datasets/metas.fixas/cache/invalidate"), "t1", "abel", "DASH_AUTHOR"))
                    .andExpect(status().isForbidden());
            mvc.perform(como(delete(BASE + "/datasets/metas.fixas"), "t1", "root", "PLATFORM_ADMIN"))
                    .andExpect(status().isNoContent());
        });
    }

    @Test
    void conexaoComCredencialNaUrlOuSemChaveERecusada() {
        comApi(mvc -> {
            mvc.perform(como(put(BASE + "/connections/erp"), "t1", "dora", "DATASET_ADMIN")
                    .content("{\"jdbcUrl\": \"jdbc:postgresql://x/db?password=123\", \"username\": \"u\"}"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("connection.url.credential"));
            mvc.perform(como(put(BASE + "/connections/erp"), "t1", "dora", "DATASET_ADMIN")
                    .content("{\"jdbcUrl\": \"jdbc:postgresql://x/db\", \"username\": \"u\", \"password\": \"123\"}"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("secret.cipher-unavailable"));
            mvc.perform(como(get(BASE + "/connections"), "t1", "abel", "DASH_AUTHOR")).andExpect(status().isForbidden());
        });
    }

    // ADR-025: conexão HTTP pela API, com o host permitido do tenant e o segredo que só entra.
    @Test
    void conexaoHttpComSegredoQueNaoVolta() {
        String chave = java.util.Base64.getEncoder().encodeToString(new byte[32]);
        ApiDeTeste.runner().withPropertyValues("archboard.secrets.master-key=k1:" + chave)
                .withBean(tech.integrall.archboard.core.dados.saida.HostResolver.class,
                        () -> host -> java.util.List.of(java.net.InetAddress.getByName("200.160.2.3")))
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    MockMvc mvc = MockMvcBuilders.webAppContextSetup(ctx).build();
                    String corpo = "{\"kind\": \"http\", \"url\": \"https://api.exemplo.com/v1\","
                            + " \"secretName\": \"Authorization\", \"secret\": \"Bearer segredo-123\"}";
                    // Sem o host na lista do tenant: recusado.
                    mvc.perform(como(put(BASE + "/connections/erp.api"), "t1", "dora", "DATASET_ADMIN").content(corpo))
                            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("outbound.host-not-allowed"));
                    mvc.perform(como(put(BASE + "/settings/http.allowed-hosts"), "t1", "tito", "DASH_ADMIN")
                            .content("{\"value\": [\"api.exemplo.com\"]}")).andExpect(status().isOk());
                    String gravada = mvc.perform(como(put(BASE + "/connections/erp.api"), "t1", "dora", "DATASET_ADMIN").content(corpo))
                            .andExpect(status().isOk()).andExpect(jsonPath("$.kind").value("http"))
                            .andExpect(jsonPath("$.hasSecret").value(true)).andExpect(jsonPath("$.secretName").value("Authorization"))
                            .andReturn().getResponse().getContentAsString();
                    String lida = mvc.perform(como(get(BASE + "/connections"), "t1", "dora", "DATASET_ADMIN"))
                            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
                    assertThat(gravada + lida).doesNotContain("segredo-123");
                });
    }
}
