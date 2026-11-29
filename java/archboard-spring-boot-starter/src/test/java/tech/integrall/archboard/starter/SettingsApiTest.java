package tech.integrall.archboard.starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.auditoria.AuditEventTypes;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.TenantSettingStore;
import tech.integrall.archboard.core.escopo.ScopeResolver;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;
import tech.integrall.archboard.core.painel.armazenamento.InMemoryDashboardStore;

/** Tarefa 5.4: {@code GET /settings} e {@code PUT /settings/{chave}}, com erros em {@code problem+json}. */
class SettingsApiTest {

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    static class Mvc {
    }

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ArchBoardAutoConfiguration.class))
            .withUserConfiguration(Mvc.class)
            .withBean(ScopeResolver.class, CabecalhosDeTeste::new)
            .withBean(DashboardStore.class, InMemoryDashboardStore::new)
            .withBean(AuditSink.class, RecordingAuditSink::new)
            .withBean(TenantSettingStore.class, InMemoryTenantSettingStore::new)
                .withBean(tech.integrall.archboard.core.dados.catalogo.DatasetStore.class, tech.integrall.archboard.core.dados.InMemoryDatasetStore::new)
                .withBean(tech.integrall.archboard.core.dados.conexao.ConnectionStore.class, tech.integrall.archboard.core.dados.InMemoryConnectionStore::new)
                .withBean(tech.integrall.archboard.core.dados.execucao.ConnectionRegistry.class, () -> (t, k) -> java.util.Optional.empty());

    private interface ComMvc {
        void run(MockMvc mvc, WebApplicationContext ctx) throws Exception;
    }

    private void comApi(ComMvc teste, String... propriedades) {
        runner.withPropertyValues(propriedades).run(ctx -> {
            assertThat(ctx).hasNotFailed();
            teste.run(MockMvcBuilders.webAppContextSetup(ctx).build(), ctx);
        });
    }

    private static MockHttpServletRequestBuilder como(MockHttpServletRequestBuilder req, String tenant, String papeis) {
        return req.header("x-teste-tenant", tenant).header("x-teste-usuario", "u-" + tenant).header("x-teste-papeis", papeis);
    }

    private static MockHttpServletRequestBuilder gravar(String chave, String valorJson) {
        return put("/api/archboard/v1/settings/" + chave).contentType(MediaType.APPLICATION_JSON)
                .content("{\"value\": " + valorJson + "}");
    }

    @Test
    void listaOCatalogoComValorEOrigem() {
        comApi((mvc, ctx) -> mvc.perform(como(get("/api/archboard/v1/settings"), "t1", "DASH_ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.key == 'data.max-rows')].value").value(5000))
                .andExpect(jsonPath("$[?(@.key == 'data.max-rows')].origin").value("CATALOG"))
                .andExpect(jsonPath("$[?(@.key == 'data.max-rows')].limit").value(50000))
                .andExpect(jsonPath("$[?(@.key == 'secrets.master-key')]").isEmpty()));
    }

    @Test
    void gravaEDevolveAOrigemTenantEAuditoria() {
        comApi((mvc, ctx) -> {
            mvc.perform(como(gravar("data.timeout", "\"10s\""), "t1", "DASH_ADMIN"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.value").value("10s"))
                    .andExpect(jsonPath("$.origin").value("TENANT"));
            assertThat(ctx.getBean(RecordingAuditSink.class).types()).contains(AuditEventTypes.SETTING_CHANGED);
        });
    }

    // Cenário: Chave desconhecida — 400, informa que a chave não existe.
    @Test
    void chaveDesconhecidaResponde400() {
        comApi((mvc, ctx) -> mvc.perform(como(gravar("dados.maximo", "10"), "t1", "DASH_ADMIN"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("setting.unknown-key"))
                .andExpect(jsonPath("$.key").value("dados.maximo"))
                .andExpect(jsonPath("$.detail").value("O parâmetro dados.maximo não existe.")));
    }

    // Cenário: Valor acima do teto — a mensagem cita o teto; chave e teto como extensões.
    @Test
    void valorAcimaDoTetoResponde400CitandoOTetoNoIdiomaPedido() {
        comApi((mvc, ctx) -> mvc.perform(como(gravar("data.max-rows", "60000"), "t1", "DASH_ADMIN")
                        .header("Accept-Language", "es"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("setting.above-ceiling"))
                .andExpect(jsonPath("$.key").value("data.max-rows"))
                .andExpect(jsonPath("$.ceiling").value(50000))
                .andExpect(jsonPath("$.detail").value("El valor de data.max-rows no puede superar 50000 (data.max-rows-ceiling).")));
    }

    // Cenário: Requisição sem idioma.
    @Test
    void semAcceptLanguageUsaOIdiomaPadraoDaInstalacao() {
        comApi((mvc, ctx) -> mvc.perform(como(gravar("dados.maximo", "10"), "t1", "DASH_ADMIN"))
                        .andExpect(jsonPath("$.detail").value("The setting dados.maximo does not exist.")),
                "archboard.default-locale=en-US");
    }

    @Test
    void semPermissaoResponde403ESemIdentidade401() {
        comApi((mvc, ctx) -> {
            mvc.perform(como(gravar("data.max-rows", "100"), "t1", "DASH_AUTHOR"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("permission.denied"));
            mvc.perform(gravar("data.max-rows", "100"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("scope.unauthenticated"));
        });
    }

    @Test
    void tenantDoEscopoNuncaDoCorpo() {
        comApi((mvc, ctx) -> {
            mvc.perform(como(gravar("data.max-rows", "100"), "t1", "DASH_ADMIN")).andExpect(status().isOk());
            mvc.perform(como(get("/api/archboard/v1/settings"), "t2", "DASH_ADMIN"))
                    .andExpect(jsonPath("$[?(@.key == 'data.max-rows')].value").value(5000));
        });
    }

    @Test
    void caminhoDaApiVemDoCatalogo() {
        comApi((mvc, ctx) -> {
            mvc.perform(como(get("/paineis/api/settings"), "t1", "DASH_ADMIN")).andExpect(status().isOk());
            mvc.perform(como(get("/api/archboard/v1/settings"), "t1", "DASH_ADMIN")).andExpect(status().isNotFound());
        }, "archboard.api-path=/paineis/api");
    }
}
