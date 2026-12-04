package tech.integrall.archboard.starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tech.integrall.archboard.starter.ApiDeTeste.BASE;
import static tech.integrall.archboard.starter.ApiDeTeste.como;
import static tech.integrall.archboard.starter.ApiDeTeste.painel;

import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Pacotes pela API: exportar e analisar (add-templates-packages-server, C.1 a C.3). */
class PacotesApiTest {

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
    void exportarEAnalisarEmOutroTenant() {
        comApi(mvc -> {
            mvc.perform(como(put(BASE + "/datasets/fixo.x"), "t1", "root", "PLATFORM_ADMIN")
                    .content("{\"name\": \"x\", \"type\": \"static\", \"scope\": {\"tenant\": \"required\"},"
                            + " \"definition\": {\"rows\": [{\"total\": 10}]}}")).andExpect(status().isOk());
            String id = JsonPath.read(mvc.perform(como(post(BASE + "/dashboards"), "t1", "root", "DASH_ADMIN").content(painel("Vendas", "fixo.x")))
                    .andReturn().getResponse().getContentAsString(), "$.id");
            byte[] zip = mvc.perform(como(post(BASE + "/packages/export"), "t1", "root", "DASH_ADMIN")
                            .content("{\"dashboardIds\": [\"" + id + "\"]}"))
                    .andExpect(status().isOk()).andExpect(header().string("Content-Type", "application/zip"))
                    .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment;")))
                    .andReturn().getResponse().getContentAsByteArray();
            mvc.perform(como(post(BASE + "/packages/analyze"), "t2", "raiz", "DASH_ADMIN")
                            .contentType(MediaType.APPLICATION_OCTET_STREAM).content(zip))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.dashboards[0].id").value(id))
                    .andExpect(jsonPath("$.dashboards[0].status").value("new"))
                    .andExpect(jsonPath("$.datasets[0].key").value("fixo.x"))
                    .andExpect(jsonPath("$.datasets[0].status").value("not-allowed"));
            mvc.perform(como(post(BASE + "/packages/analyze"), "t1", "root", "DASH_ADMIN")
                            .contentType(MediaType.APPLICATION_OCTET_STREAM).content(zip))
                    .andExpect(jsonPath("$.dashboards[0].status").value("conflict"));
            // Importar: no t2, criado com o mesmo id; no t1, conflito exige escolha e a cópia ganha id novo.
            mvc.perform(como(post(BASE + "/packages/import"), "t2", "raiz", "DASH_ADMIN")
                            .contentType(MediaType.APPLICATION_OCTET_STREAM).content(zip))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.created[0]").value(id));
            mvc.perform(como(post(BASE + "/packages/import"), "t1", "root", "DASH_ADMIN")
                            .contentType(MediaType.APPLICATION_OCTET_STREAM).content(zip))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("package.choice.invalid"));
            mvc.perform(como(post(BASE + "/packages/import").param("choice", id + ":copy"), "t1", "root", "DASH_ADMIN")
                            .contentType(MediaType.APPLICATION_OCTET_STREAM).content(zip))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.copies['" + id + "']").exists());
            mvc.perform(como(post(BASE + "/packages/export"), "t1", "ana", "DASH_AUTHOR").content("{\"dashboardIds\": [\"" + id + "\"]}"))
                    .andExpect(status().isForbidden());
        });
    }

    // Cenário "Caminho fora da raiz".
    @Test
    void caminhoForaDaRaizRecusado() {
        comApi(mvc -> {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (ZipOutputStream z = new ZipOutputStream(out)) {
                z.putNextEntry(new ZipEntry("../../etc/cron.d/x"));
                z.write("x".getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
            mvc.perform(como(post(BASE + "/packages/analyze"), "t1", "root", "DASH_ADMIN")
                            .contentType(MediaType.APPLICATION_OCTET_STREAM).content(out.toByteArray()))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("package.path.invalid"));
        });
    }
}
