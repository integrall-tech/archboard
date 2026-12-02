package tech.integrall.archboard.starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tech.integrall.archboard.starter.ApiDeTeste.BASE;
import static tech.integrall.archboard.starter.ApiDeTeste.como;
import static tech.integrall.archboard.starter.ApiDeTeste.painel;

import com.jayway.jsonpath.JsonPath;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tech.integrall.archboard.core.dados.conexao.ConnectionKind;
import tech.integrall.archboard.core.dados.conexao.StoredConnection;
import tech.integrall.archboard.core.dados.saida.HostResolver;
import tech.integrall.archboard.core.dados.stream.StreamConnector;
import tech.integrall.archboard.core.dados.stream.StreamSpec;

/** Canal SSE de tempo real pela API (spec realtime-data; ADR-011, adendo), com um broker falso. */
class TempoRealApiTest {

    /** Broker falso, com prioridade sobre o conector MQTT do módulo. */
    @Order(Ordered.HIGHEST_PRECEDENCE)
    static final class BrokerFalso implements StreamConnector {
        static final List<Listener> ABERTAS = new CopyOnWriteArrayList<>();

        @Override
        public ConnectionKind kind() {
            return ConnectionKind.MQTT;
        }

        @Override
        public Subscription subscribe(String tenantId, StoredConnection c, String secret, StreamSpec spec, Listener l) {
            ABERTAS.add(l);
            l.onStatus(Status.CONNECTED);
            return () -> ABERTAS.remove(l);
        }

        static void publicar(String json) {
            ABERTAS.forEach(l -> l.onMessage(json.getBytes(StandardCharsets.UTF_8)));
        }
    }

    private static final String STREAM = "{\"name\": \"Pedidos\", \"type\": \"stream\", \"connection\": \"fabrica\","
            + " \"scope\": {\"tenant\": \"required\"}, \"definition\": {\"topic\": \"pedidos/+/novos\","
            + " \"tenantField\": \"$.tenant\", \"fields\": {\"pedidos\": \"$.total\"}}}";

    @Test
    void canalSseComEscopoPorMensagemEDadosRecusados() {
        BrokerFalso.ABERTAS.clear();
        ApiDeTeste.runner().withPropertyValues("archboard.secrets.master-key=k1:" + Base64.getEncoder().encodeToString(new byte[32]))
                .withBean(HostResolver.class, () -> host -> List.of(InetAddress.getByName("200.160.2.3")))
                .withBean(BrokerFalso.class, BrokerFalso::new)
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    MockMvc mvc = MockMvcBuilders.webAppContextSetup(ctx).build();
                    mvc.perform(como(put(BASE + "/settings/http.allowed-hosts"), "t1", "tito", "DASH_ADMIN")
                            .content("{\"value\": [\"broker.exemplo.com\"]}")).andExpect(status().isOk());
                    mvc.perform(como(put(BASE + "/connections/fabrica"), "t1", "root", "PLATFORM_ADMIN")
                            .content("{\"kind\": \"mqtt\", \"url\": \"ssl://broker.exemplo.com:8883\", \"username\": \"painel\","
                                    + " \"secret\": \"senha-do-broker\"}")).andExpect(status().isOk());
                    mvc.perform(como(put(BASE + "/datasets/pedidos.ao-vivo"), "t1", "root", "PLATFORM_ADMIN").content(STREAM))
                            .andExpect(status().isOk());
                    String id = JsonPath.read(mvc.perform(como(post(BASE + "/dashboards"), "t1", "ana", "DASH_PUBLISHER")
                            .content(painel("Telão", "pedidos.ao-vivo"))).andReturn().getResponse().getContentAsString(), "$.id");

                    // Cenário: Telão com MQTT — o navegador abre só o canal do servidor.
                    MockHttpServletResponse canal = mvc.perform(como(get(BASE + "/streams/pedidos.ao-vivo"), "t1", "ana", "DASH_PUBLISHER")
                                    .param("dashboardId", id).param("widgetId", "w1"))
                            .andExpect(request().asyncStarted()).andReturn().getResponse();
                    BrokerFalso.publicar("{\"tenant\": \"t2\", \"total\": 999}");
                    BrokerFalso.publicar("{\"tenant\": \"t1\", \"total\": 3415}");
                    String sse = canal.getContentAsString();
                    assertThat(sse).contains("event:status").contains("\"state\":\"connected\"")
                            .contains("event:data").contains("\"pedidos\":3415").doesNotContain("999");
                    assertThat(sse).doesNotContain("broker.exemplo.com").doesNotContain("senha-do-broker").doesNotContain("pedidos/+");
                    assertThat(canal.getContentType()).startsWith("text/event-stream");

                    // Cenário: Prévia de tempo real — quem gere datasets vê as mensagens, sem painel.
                    MockHttpServletResponse previa = mvc.perform(como(get(BASE + "/datasets/pedidos.ao-vivo/preview-stream"), "t1", "root",
                            "PLATFORM_ADMIN")).andExpect(request().asyncStarted()).andReturn().getResponse();
                    BrokerFalso.publicar("{\"tenant\": \"t1\", \"total\": 3416}");
                    assertThat(previa.getContentAsString()).contains("\"pedidos\":3416");
                    mvc.perform(como(get(BASE + "/datasets/pedidos.ao-vivo/preview-stream"), "t1", "ana", "DASH_PUBLISHER"))
                            .andExpect(status().isForbidden());
                    // A prévia de linhas recusa dataset stream.
                    mvc.perform(como(post(BASE + "/datasets/pedidos.ao-vivo/preview"), "t1", "root", "PLATFORM_ADMIN").content("{}"))
                            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("dataset.stream.wrong-type"));
                    // Dataset stream em /data: recusado com o código próprio.
                    mvc.perform(como(post(BASE + "/data"), "t1", "ana", "DASH_PUBLISHER")
                                    .content("{\"dashboardId\": \"" + id + "\", \"widgetId\": \"w1\", \"dataset\": \"pedidos.ao-vivo\"}"))
                            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("dataset.stream.wrong-type"));
                    // Widget que não usa o dataset: canal recusado sem assinar.
                    int antes = BrokerFalso.ABERTAS.size();
                    mvc.perform(como(get(BASE + "/streams/outro.dataset"), "t1", "ana", "DASH_PUBLISHER")
                            .param("dashboardId", id).param("widgetId", "w1")).andExpect(status().isForbidden())
                            .andExpect(jsonPath("$.code").value("data.dataset.not-referenced"));
                    assertThat(BrokerFalso.ABERTAS).hasSize(antes);
                });
    }

    // Cenário (data-access): Tempo real no telão pelo link.
    @Test
    void canalPeloLinkDeExibicao() {
        BrokerFalso.ABERTAS.clear();
        ApiDeTeste.runner().withPropertyValues("archboard.secrets.master-key=k1:" + Base64.getEncoder().encodeToString(new byte[32]))
                .withBean(HostResolver.class, () -> host -> List.of(InetAddress.getByName("200.160.2.3")))
                .withBean(BrokerFalso.class, BrokerFalso::new)
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    MockMvc mvc = MockMvcBuilders.webAppContextSetup(ctx).build();
                    mvc.perform(como(put(BASE + "/settings/http.allowed-hosts"), "t1", "tito", "DASH_ADMIN")
                            .content("{\"value\": [\"broker.exemplo.com\"]}")).andExpect(status().isOk());
                    mvc.perform(como(put(BASE + "/connections/fabrica"), "t1", "root", "PLATFORM_ADMIN")
                            .content("{\"kind\": \"mqtt\", \"url\": \"tcp://broker.exemplo.com:1883\"}")).andExpect(status().isOk());
                    mvc.perform(como(put(BASE + "/datasets/pedidos.ao-vivo"), "t1", "root", "PLATFORM_ADMIN").content(STREAM))
                            .andExpect(status().isOk());
                    String id = JsonPath.read(mvc.perform(como(post(BASE + "/dashboards"), "t1", "ana", "DASH_PUBLISHER")
                            .content(painel("Telão", "pedidos.ao-vivo"))).andReturn().getResponse().getContentAsString(), "$.id");
                    String release = JsonPath.read(mvc.perform(como(post(BASE + "/dashboards/" + id + "/releases"), "t1", "ana",
                            "DASH_PUBLISHER").content("{}")).andReturn().getResponse().getContentAsString(), "$.id");
                    String token = JsonPath.read(mvc.perform(como(post(BASE + "/dashboards/" + id + "/releases/" + release
                                    + "/display-links"), "t1", "ana", "DASH_PUBLISHER").content("{\"name\": \"TV\", \"validityDays\": 5}"))
                            .andReturn().getResponse().getContentAsString(), "$.token");

                    MockHttpServletResponse canal = mvc.perform(get(BASE + "/display/streams/pedidos.ao-vivo")
                                    .header("Authorization", "Display " + token).param("widgetId", "w1"))
                            .andExpect(request().asyncStarted()).andReturn().getResponse();
                    BrokerFalso.publicar("{\"tenant\": \"t1\", \"total\": 7}");
                    assertThat(canal.getContentAsString()).contains("\"pedidos\":7");
                    // Sem token: 401, sem abrir canal.
                    mvc.perform(get(BASE + "/display/streams/pedidos.ao-vivo").param("widgetId", "w1"))
                            .andExpect(status().isUnauthorized());
                });
    }

    // ADR-011, adendo, item 5: só o transporte SSE existe; websocket impede a subida.
    @Test
    void transporteWebsocketNaoSobe() {
        ApiDeTeste.runner().withPropertyValues("archboard.stream.transport=websocket").run(ctx -> {
            assertThat(ctx).hasFailed();
            assertThat(ctx.getStartupFailure()).rootCause().hasMessageContaining("stream.transport.unavailable");
        });
    }
}
