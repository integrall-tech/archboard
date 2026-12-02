package tech.integrall.archboard.starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tech.integrall.archboard.starter.ApiDeTeste.BASE;
import static tech.integrall.archboard.starter.ApiDeTeste.como;
import static tech.integrall.archboard.starter.ApiDeTeste.painel;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * Dataset http de ponta a ponta pela API (RFC-002, seção 3.1; ADR-025): conexão com cabeçalho secreto, dataset,
 * painel e {@code POST /data}. A API de origem é um servidor local; por isso a instalação desliga o bloqueio de
 * endereços privados e o tenant permite 127.0.0.1.
 */
class DatasetHttpApiTest {

    @Test
    void conexaoDatasetEPainelComDadosDaApi() throws Exception {
        AtomicReference<String> autorizacao = new AtomicReference<>();
        AtomicReference<String> query = new AtomicReference<>();
        HttpServer api = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        api.createContext("/", ex -> {
            autorizacao.set(ex.getRequestHeaders().getFirst("Authorization"));
            query.set(ex.getRequestURI().getRawQuery());
            byte[] b = "{\"data\": [{\"vendedor\": \"Ana Prado\", \"total\": 184320}]}".getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        api.start();
        try {
            String chave = Base64.getEncoder().encodeToString(new byte[32]);
            ApiDeTeste.runner().withPropertyValues("archboard.secrets.master-key=k1:" + chave,
                    "archboard.security.block-private-hosts=false").run(ctx -> {
                assertThat(ctx).hasNotFailed();
                MockMvc mvc = MockMvcBuilders.webAppContextSetup(ctx).build();
                mvc.perform(como(put(BASE + "/settings/http.allowed-hosts"), "t1", "tito", "DASH_ADMIN")
                        .content("{\"value\": [\"127.0.0.1\"]}")).andExpect(status().isOk());
                mvc.perform(como(put(BASE + "/connections/erp.api"), "t1", "root", "PLATFORM_ADMIN")
                        .content("{\"kind\": \"http\", \"url\": \"http://127.0.0.1:" + api.getAddress().getPort() + "/v1\","
                                + " \"secretName\": \"Authorization\", \"secret\": \"Bearer segredo-123\"}"))
                        .andExpect(status().isOk());
                mvc.perform(como(put(BASE + "/datasets/erp.ranking"), "t1", "root", "PLATFORM_ADMIN")
                        .content("{\"name\": \"Ranking\", \"type\": \"http\", \"connection\": \"erp.api\","
                                + " \"scope\": {\"tenant\": \"required\"},"
                                + " \"definition\": {\"path\": \"/ranking?empresa={{tenantId}}\", \"resultPath\": \"$.data\"}}"))
                        .andExpect(status().isOk());
                String id = JsonPath.read(mvc.perform(como(post(BASE + "/dashboards"), "t1", "ana", "DASH_PUBLISHER")
                        .content(painel("Ranking", "erp.ranking"))).andReturn().getResponse().getContentAsString(), "$.id");

                String resposta = mvc.perform(como(post(BASE + "/data"), "t1", "ana", "DASH_PUBLISHER")
                                .content("{\"dashboardId\": \"" + id + "\", \"widgetId\": \"w1\", \"dataset\": \"erp.ranking\"}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.rows[0].vendedor").value("Ana Prado"))
                        .andExpect(jsonPath("$.rows[0].total").value(184320))
                        .andReturn().getResponse().getContentAsString();
                // Cenário: Testar um dataset http — a prévia de quem gere datasets, sem painel.
                mvc.perform(como(post(BASE + "/datasets/erp.ranking/preview"), "t1", "root", "PLATFORM_ADMIN").content("{}"))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.rows[0].vendedor").value("Ana Prado"))
                        .andExpect(jsonPath("$.meta.cached").value(false));
                // Cenário: Sem permissão de gerir datasets.
                mvc.perform(como(post(BASE + "/datasets/erp.ranking/preview"), "t1", "vera", "DASH_VIEWER").content("{}"))
                        .andExpect(status().isForbidden());
                // O segredo foi à API, mas não volta ao navegador; o tenant veio do escopo do servidor.
                assertThat(autorizacao.get()).isEqualTo("Bearer segredo-123");
                assertThat(query.get()).isEqualTo("empresa=t1");
                assertThat(resposta).doesNotContain("segredo-123").doesNotContain("127.0.0.1");
            });
        } finally {
            api.stop(0);
        }
    }
}
