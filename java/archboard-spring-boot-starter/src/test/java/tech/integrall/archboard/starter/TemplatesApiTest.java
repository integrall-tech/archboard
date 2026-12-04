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
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Templates pela API (RFC-004, seção 4; add-templates-packages-server, B.1 a B.4). */
class TemplatesApiTest {

    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13};
    static final String AUTOR = "DASH_AUTHOR";

    private interface Corpo {
        void run(MockMvc mvc) throws Exception;
    }

    private void comApi(Corpo c) {
        ApiDeTeste.runner().run(ctx -> {
            assertThat(ctx).hasNotFailed();
            c.run(MockMvcBuilders.webAppContextSetup(ctx).build());
        });
    }

    // Cenário "Template com dataset ausente".
    @Test
    void produtoDoClasspathListadoEAplicadoComRelatorio() {
        comApi(mvc -> {
            mvc.perform(como(put(BASE + "/datasets/fixo.x"), "t1", "root", "PLATFORM_ADMIN")
                    .content("{\"name\": \"x\", \"type\": \"static\", \"scope\": {\"tenant\": \"required\"},"
                            + " \"definition\": {\"rows\": [{\"total\": 10}]}}")).andExpect(status().isOk());
            mvc.perform(como(get(BASE + "/templates"), "t1", "ana", AUTOR)).andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].id").value("product:gestor-comercial"))
                    .andExpect(jsonPath("$[0].widgetCount").value(2))
                    .andExpect(jsonPath("$[0].missingDatasets[0]").value("clientes.cobertura"))
                    .andExpect(jsonPath("$[0].thumbnail").value(true));
            mvc.perform(como(get(BASE + "/templates/product:gestor-comercial/thumbnail"), "t1", "ana", AUTOR))
                    .andExpect(status().isOk()).andExpect(header().string("Content-Type", "image/png"))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"));
            mvc.perform(como(post(BASE + "/templates/product:gestor-comercial/apply"), "t1", "ana", AUTOR)
                            .content("{\"name\": \"Meu painel\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.dashboard.name").value("Meu painel"))
                    .andExpect(jsonPath("$.presentDatasets[0]").value("fixo.x"))
                    .andExpect(jsonPath("$.missingDatasets[0]").value("clientes.cobertura"));
            mvc.perform(como(get(BASE + "/templates"), "t1", "caio", "DASH_VIEWER")).andExpect(status().isForbidden());
        });
    }

    @Test
    void salvarComoTemplateDoTenantEApagarSoAdmin() {
        comApi(mvc -> {
            String painelId = JsonPath.read(mvc.perform(como(post(BASE + "/dashboards"), "t1", "ana", AUTOR).content(painel("Diretoria", "fixo.x")))
                    .andReturn().getResponse().getContentAsString(), "$.id");
            String criado = mvc.perform(como(post(BASE + "/templates"), "t1", "ana", AUTOR)
                            .content("{\"dashboardId\": \"" + painelId + "\", \"name\": \"Diretoria semanal\", \"category\": \"Diretoria\","
                                    + " \"thumbnail\": \"" + Base64.getEncoder().encodeToString(PNG) + "\"}"))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.source").value("tenant"))
                    .andExpect(jsonPath("$.document.id").doesNotExist())
                    .andReturn().getResponse().getContentAsString();
            String id = JsonPath.read(criado, "$.id");
            mvc.perform(como(get(BASE + "/templates"), "t2", "bia", AUTOR))
                    .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].source").value("product"));
            mvc.perform(como(post(BASE + "/templates"), "t1", "ana", AUTOR)
                            .content("{\"dashboardId\": \"" + painelId + "\", \"name\": \"X\", \"thumbnail\": \"PHN2Zy8+\"}"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("template.thumbnail.invalid"));
            mvc.perform(como(delete(BASE + "/templates/" + id), "t1", "ana", AUTOR)).andExpect(status().isForbidden());
            mvc.perform(como(delete(BASE + "/templates/product:gestor-comercial"), "t1", "root", "DASH_ADMIN"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("template.read-only"));
            mvc.perform(como(delete(BASE + "/templates/" + id), "t1", "root", "DASH_ADMIN")).andExpect(status().isNoContent());
        });
    }
}
