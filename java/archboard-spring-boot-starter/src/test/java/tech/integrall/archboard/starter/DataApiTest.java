package tech.integrall.archboard.starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.TenantSettingStore;
import tech.integrall.archboard.core.dados.InMemoryConnectionStore;
import tech.integrall.archboard.core.dados.InMemoryDatasetStore;
import tech.integrall.archboard.core.dados.catalogo.DatasetService;
import tech.integrall.archboard.core.dados.catalogo.DatasetStore;
import tech.integrall.archboard.core.dados.conexao.ConnectionStore;
import tech.integrall.archboard.core.dados.execucao.ConnectionRegistry;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.escopo.ScopeResolver;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;
import tech.integrall.archboard.core.painel.armazenamento.InMemoryDashboardStore;
import tech.integrall.archboard.core.permissao.Roles;
import tools.jackson.databind.json.JsonMapper;

/** {@code POST /data} pela API (RFC-002, seção 4; tarefa 4.6). */
class DataApiTest {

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
            .withBean(DatasetStore.class, InMemoryDatasetStore::new)
            .withBean(ConnectionStore.class, InMemoryConnectionStore::new)
            .withBean(ConnectionRegistry.class, () -> (t, k) -> Optional.empty());

    private static final Scope ROOT = new Scope("t1", "root", Set.of(Roles.PLATFORM_ADMIN, Roles.DASH_PUBLISHER), Map.of());

    @Test
    void respondeCamposLinhasEMetaEValidaOCorpo() {
        runner.run(ctx -> {
            assertThat(ctx).hasNotFailed();
            JsonMapper m = JsonMapper.builder().build();
            ctx.getBean(DatasetService.class).save(ROOT, m.readTree("{\"key\": \"metas.fixas\", \"name\": \"Metas\","
                    + " \"type\": \"static\", \"scope\": {\"tenant\": \"required\"},"
                    + " \"output\": [{\"field\": \"equipe\", \"type\": \"string\"}, {\"field\": \"meta\", \"type\": \"number\", \"unit\": \"BRL\"}],"
                    + " \"definition\": {\"rows\": [{\"equipe\": \"Norte\", \"meta\": 480000}]}}"));
            String painel = ctx.getBean(DashboardService.class).create(ROOT, "{\"schemaVersion\": 1, \"name\": \"Metas\","
                    + " \"layout\": {\"mode\": \"grid\", \"columns\": 24, \"rowHeight\": 16, \"gap\": 8, \"breakpoints\": {}},"
                    + " \"widgets\": [{\"id\": \"w8\", \"type\": \"bar\", \"typeVersion\": 1,"
                    + " \"placement\": {\"lg\": {\"x\": 0, \"y\": 0, \"w\": 12, \"h\": 8}}, \"data\": {\"dataset\": \"metas.fixas\"}}]}").id();
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(ctx).build();

            mvc.perform(chamada("{\"dashboardId\": \"" + painel + "\", \"widgetId\": \"w8\", \"dataset\": \"metas.fixas\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.fields[1].field").value("meta"))
                    .andExpect(jsonPath("$.fields[1].unit").value("BRL"))
                    .andExpect(jsonPath("$.rows[0].equipe").value("Norte"))
                    .andExpect(jsonPath("$.meta.cached").value(false))
                    .andExpect(jsonPath("$.meta.truncated").value(false))
                    .andExpect(jsonPath("$.meta.generatedAt").isString());

            mvc.perform(chamada("{\"dashboardId\": \"" + painel + "\", \"widgetId\": \"w8\", \"dataset\": \"metas.fixas\","
                            + " \"params\": {\"tenantId\": \"t2\"}}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.code").value("data.param.reserved"))
                    .andExpect(jsonPath("$.name").value("tenantId"));

            mvc.perform(chamada("{\"dashboardId\": \"" + painel + "\", \"widgetId\": \"w8\", \"dataset\": \"outro\"}"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("data.dataset.not-referenced"));
        });
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder chamada(String corpo) {
        return post("/api/archboard/v1/data").contentType(MediaType.APPLICATION_JSON).content(corpo)
                .header("x-teste-tenant", "t1").header("x-teste-usuario", "ana").header("x-teste-papeis", "DASH_AUTHOR");
    }
}
