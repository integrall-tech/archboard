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

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tech.integrall.archboard.core.assistente.AssistantEvent;
import tech.integrall.archboard.core.assistente.AssistantSessionStore;
import tech.integrall.archboard.core.assistente.AssistantTools;
import tech.integrall.archboard.core.assistente.DesignAssistant;
import tech.integrall.archboard.core.assistente.InMemoryAssistantSessionStore;
import tools.jackson.databind.json.JsonMapper;

/** API de sessões do assistente (add-design-assistant, 1.5 e 2.1; RFC-004, seção 2.3). */
class AssistenteApiTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String AUTOR = "DASH_AUTHOR";

    private static final String CATALOGO = """
            [{"type": "kpi-card", "typeVersion": 1, "category": "indicator", "aiDescription": "Um número."},
             {"type": "gauge", "typeVersion": 1, "category": "indicator", "aiDescription": "Atingimento de meta."}]""";

    /** Propõe um medidor, mostra o rascunho e responde em texto. */
    static final DesignAssistant MEDIDOR = (request, tools, events) -> {
        events.emit(new AssistantEvent.Text("Proponho um medidor."));
        var r = tools.call(AssistantTools.PROPOSE_PATCH, JSON.readTree("""
                {"summary": "Medidor da meta", "ops": [{"op": "addWidget", "widget": {"type": "gauge", "typeVersion": 1,
                 "placement": {"lg": {"x": 6, "y": 0, "w": 6, "h": 6}}}}]}"""));
        tools.call(AssistantTools.RENDER_DRAFT, JSON.createObjectNode().put("draftId", r.path("draftId").asString()));
    };

    private interface Corpo {
        void run(MockMvc mvc) throws Exception;
    }

    private void comApi(WebApplicationContextRunner runner, Corpo c) {
        runner.withBean(AssistantSessionStore.class, InMemoryAssistantSessionStore::new).run(ctx -> {
            assertThat(ctx).hasNotFailed();
            c.run(MockMvcBuilders.webAppContextSetup(ctx).build());
        });
    }

    private static String painel(MockMvc mvc) throws Exception {
        return JsonPath.read(mvc.perform(como(post(BASE + "/dashboards"), "t1", "ana", AUTOR).content(ApiDeTeste.painel("Vendas", "x")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private static String sessao(MockMvc mvc, String painel) throws Exception {
        return JsonPath.read(mvc.perform(como(post(BASE + "/assistant/sessions"), "t1", "ana", AUTOR)
                        .content("{\"dashboardId\": \"" + painel + "\", \"widgetTypes\": " + CATALOGO + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    /** Espera o canal terminar ({@code done} ou {@code error}) e devolve o texto SSE. */
    private static String fim(MockHttpServletResponse canal) throws Exception {
        for (int i = 0; i < 100; i++) {
            String sse = canal.getContentAsString();
            if (sse.contains("event:done") || sse.contains("event:error")) {
                return sse;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("o canal não terminou: " + canal.getContentAsString());
    }

    // Cenário: Instalação sem chave — sem implementação, o botão some e a API responde 403.
    @Test
    void semImplementacaoBotaoSomeEApiRecusa() {
        comApi(ApiDeTeste.runner(), mvc -> {
            String painel = painel(mvc);
            mvc.perform(como(get(BASE + "/settings/effective"), "t1", "ana", AUTOR))
                    .andExpect(status().isOk()).andExpect(jsonPath("$['assistant.enabled']").value(false));
            mvc.perform(como(post(BASE + "/assistant/sessions"), "t1", "ana", AUTOR)
                            .content("{\"dashboardId\": \"" + painel + "\", \"widgetTypes\": " + CATALOGO + "}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("assistant.unavailable"));
        });
    }

    @Test
    void mensagemEmSseRascunhoDecisaoEHistorico() {
        comApi(ApiDeTeste.runner().withBean(DesignAssistant.class, () -> MEDIDOR), mvc -> {
            mvc.perform(como(get(BASE + "/settings/effective"), "t1", "ana", AUTOR))
                    .andExpect(jsonPath("$['assistant.enabled']").value(true));
            String painel = painel(mvc);
            String sessao = sessao(mvc, painel);

            MockHttpServletResponse canal = mvc.perform(como(post(BASE + "/assistant/sessions/" + sessao + "/messages"), "t1", "ana", AUTOR)
                            .header("Accept-Language", "pt-BR").content("{\"text\": \"Adicione um medidor\", \"selection\": [\"w1\"]}"))
                    .andExpect(request().asyncStarted()).andReturn().getResponse();
            String sse = fim(canal);
            assertThat(canal.getContentType()).startsWith("text/event-stream");
            assertThat(sse).contains("event:text").contains("Proponho um medidor.").contains("event:tool")
                    .contains("event:draft").contains("Medidor da meta").contains("event:done").doesNotContain("event:error");

            String historico = mvc.perform(como(get(BASE + "/assistant/sessions").param("dashboardId", painel), "t1", "ana", AUTOR))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(sessao))
                    .andExpect(jsonPath("$.messages[0].role").value("user"))
                    .andExpect(jsonPath("$.messages[1].text").value("Proponho um medidor."))
                    .andExpect(jsonPath("$.drafts[0].decision").doesNotExist())
                    .andReturn().getResponse().getContentAsString();
            String rascunho = JsonPath.read(historico, "$.drafts[0].draftId");

            String decisao = BASE + "/assistant/sessions/" + sessao + "/drafts/" + rascunho + "/decision";
            mvc.perform(como(post(decisao), "t1", "ana", AUTOR).content("{\"decision\": \"accepted\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.decision").value("accepted"))
                    .andExpect(jsonPath("$.patch.ops[0].op").value("addWidget"));
            mvc.perform(como(post(decisao), "t1", "ana", AUTOR).content("{\"decision\": \"discarded\"}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("assistant.draft.decided"));
            // Sessão de outro usuário responde como inexistente.
            mvc.perform(como(post(decisao), "t1", "bia", AUTOR).content("{\"decision\": \"accepted\"}"))
                    .andExpect(status().isNotFound());
            // Ninguém mais tem conversa nesse painel.
            mvc.perform(como(get(BASE + "/assistant/sessions").param("dashboardId", painel), "t1", "bia", AUTOR))
                    .andExpect(status().isNoContent());
        });
    }

    // Cenário: Assistente desligado; catálogo inválido; mensagem vazia; sem permissão de editar.
    @Test
    void recusasComCodigoEstavel() {
        comApi(ApiDeTeste.runner().withBean(DesignAssistant.class, () -> MEDIDOR), mvc -> {
            String painel = painel(mvc);
            mvc.perform(como(post(BASE + "/assistant/sessions"), "t1", "ana", AUTOR)
                            .content("{\"dashboardId\": \"" + painel + "\", \"widgetTypes\": [{\"type\": \"kpi-card\"}]}"))
                    .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("assistant.catalog.invalid"))
                    .andExpect(jsonPath("$.violations[0].path").value("$.widgetTypes[0].category"));
            mvc.perform(como(post(BASE + "/assistant/sessions"), "t1", "caio", "DASH_VIEWER")
                            .content("{\"dashboardId\": \"" + painel + "\", \"widgetTypes\": " + CATALOGO + "}"))
                    .andExpect(status().isForbidden());
            String sessao = sessao(mvc, painel);
            mvc.perform(como(post(BASE + "/assistant/sessions/" + sessao + "/messages"), "t1", "ana", AUTOR).content("{\"text\": \"\"}"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("assistant.request.invalid"));

            mvc.perform(como(put(BASE + "/settings/assistant.enabled"), "t1", "root", "DASH_ADMIN").content("{\"value\": false}"))
                    .andExpect(status().isOk());
            mvc.perform(como(get(BASE + "/settings/effective"), "t1", "ana", AUTOR))
                    .andExpect(jsonPath("$['assistant.enabled']").value(false));
            mvc.perform(como(post(BASE + "/assistant/sessions/" + sessao + "/messages"), "t1", "ana", AUTOR).content("{\"text\": \"oi\"}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("assistant.disabled"));
        });
    }

    // ADR-026, itens 1 e 5: com o módulo archboard-assistant no classpath, o padrão só vale com a chave, e o do
    // hospedeiro tem preferência.
    @Test
    void moduloPadraoSoComChaveEOHospedeiroTemPreferencia() {
        comApi(ApiDeTeste.runner(), mvc -> mvc.perform(como(get(BASE + "/settings/effective"), "t1", "ana", AUTOR))
                .andExpect(jsonPath("$['assistant.enabled']").value(false)));
        comApi(ApiDeTeste.runner().withPropertyValues("archboard.assistant.api-key=sk-or-teste"), mvc -> {
            mvc.perform(como(get(BASE + "/settings/effective"), "t1", "ana", AUTOR))
                    .andExpect(jsonPath("$['assistant.enabled']").value(true));
            // A chave nunca aparece na API de parâmetros.
            String todos = mvc.perform(como(get(BASE + "/settings"), "t1", "root", "DASH_ADMIN"))
                    .andReturn().getResponse().getContentAsString();
            assertThat(todos).doesNotContain("sk-or-teste");
        });
        ApiDeTeste.runner().withPropertyValues("archboard.assistant.api-key=sk-or-teste")
                .withBean(AssistantSessionStore.class, InMemoryAssistantSessionStore::new)
                .withBean(DesignAssistant.class, () -> MEDIDOR).run(ctx -> {
                    assertThat(ctx.getBean(tech.integrall.archboard.core.assistente.DesignAssistantFactory.class))
                            .isInstanceOf(tech.integrall.archboard.assistant.DefaultDesignAssistantFactory.class);
                    var servico = ctx.getBean(tech.integrall.archboard.core.assistente.AssistantService.class);
                    java.lang.reflect.Field f = servico.getClass().getDeclaredField("assistant");
                    f.setAccessible(true);
                    assertThat(f.get(servico)).isSameAs(MEDIDOR);
                });
    }

    // ADR-026, adendo: chave do provedor numa conexão llm do tenant. Cenários: Tenant com chave própria; Conexão de
    // outro tipo; Dataset numa conexão llm.
    @Test
    void chaveNumaConexaoLlmDoTenant() {
        String mestra = java.util.Base64.getEncoder().encodeToString(new byte[32]);
        comApi(ApiDeTeste.runner().withPropertyValues("archboard.secrets.master-key=k1:" + mestra,
                "archboard.security.block-private-hosts=false"), mvc -> {
            mvc.perform(como(put(BASE + "/settings/http.allowed-hosts"), "t1", "tito", "DASH_ADMIN")
                    .content("{\"value\": [\"127.0.0.1\"]}")).andExpect(status().isOk());
            // Sem chave na instalação e sem conexão: indisponível.
            mvc.perform(como(get(BASE + "/settings/effective"), "t1", "ana", AUTOR))
                    .andExpect(jsonPath("$['assistant.enabled']").value(false));

            mvc.perform(como(put(BASE + "/connections/ia.openrouter"), "t1", "root", "PLATFORM_ADMIN")
                            .content("{\"kind\": \"llm\", \"url\": \"https://127.0.0.1:1/api/v1\", \"secret\": \"sk-or-do-tenant\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.kind").value("llm"));
            mvc.perform(como(put(BASE + "/connections/erp.api"), "t1", "root", "PLATFORM_ADMIN")
                            .content("{\"kind\": \"http\", \"url\": \"https://127.0.0.1:1/v1\", \"secretName\": \"Authorization\","
                                    + " \"secret\": \"Bearer x\"}"))
                    .andExpect(status().isOk());
            String conexoes = mvc.perform(como(get(BASE + "/connections"), "t1", "root", "PLATFORM_ADMIN"))
                    .andReturn().getResponse().getContentAsString();
            assertThat(conexoes).contains("ia.openrouter").doesNotContain("sk-or-do-tenant");

            // Conexão de outro tipo: recusada ao gravar o parâmetro.
            mvc.perform(como(put(BASE + "/settings/assistant.connection"), "t1", "tito", "DASH_ADMIN")
                            .content("{\"value\": \"erp.api\"}"))
                    .andExpect(status().is4xxClientError()).andExpect(jsonPath("$.code").value("assistant.connection.invalid"));
            mvc.perform(como(put(BASE + "/settings/assistant.connection"), "t1", "tito", "DASH_ADMIN")
                            .content("{\"value\": \"ia.openrouter\"}"))
                    .andExpect(status().isOk());
            // Tenant com chave própria: o botão aparece; outro tenant, sem conexão, continua sem.
            mvc.perform(como(get(BASE + "/settings/effective"), "t1", "ana", AUTOR))
                    .andExpect(jsonPath("$['assistant.enabled']").value(true));
            mvc.perform(como(get(BASE + "/settings/effective"), "t2", "ana", AUTOR))
                    .andExpect(jsonPath("$['assistant.enabled']").value(false));
            String todos = mvc.perform(como(get(BASE + "/settings"), "t1", "tito", "DASH_ADMIN"))
                    .andReturn().getResponse().getContentAsString();
            assertThat(todos).doesNotContain("sk-or-do-tenant");

            // Dataset numa conexão llm: recusado.
            mvc.perform(como(put(BASE + "/datasets/ia.dados"), "t1", "root", "PLATFORM_ADMIN")
                            .content("{\"name\": \"X\", \"type\": \"http\", \"connection\": \"ia.openrouter\","
                                    + " \"scope\": {\"tenant\": \"required\"}, \"definition\": {\"path\": \"/x\"}}"))
                    .andExpect(status().is4xxClientError()).andExpect(jsonPath("$.code").value("dataset.connection.kind"));
        });
    }
}
