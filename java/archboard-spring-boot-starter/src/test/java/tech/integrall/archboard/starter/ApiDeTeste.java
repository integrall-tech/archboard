package tech.integrall.archboard.starter;

import java.util.Optional;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.TenantSettingStore;
import tech.integrall.archboard.core.dados.InMemoryConnectionStore;
import tech.integrall.archboard.core.dados.InMemoryDatasetStore;
import tech.integrall.archboard.core.dados.catalogo.DatasetStore;
import tech.integrall.archboard.core.dados.conexao.ConnectionStore;
import tech.integrall.archboard.core.dados.execucao.ConnectionRegistry;
import tech.integrall.archboard.core.escopo.ScopeResolver;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;
import tech.integrall.archboard.core.painel.armazenamento.InMemoryDashboardStore;

/** Contexto web de teste com armazenamentos em memória e escopo por cabeçalhos. */
final class ApiDeTeste {

    static final String BASE = "/api/archboard/v1";

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    static class Mvc {

        /** Importação de pacotes sobre as lojas em memória do teste (ADR-028). */
        @org.springframework.context.annotation.Bean
        tech.integrall.archboard.core.pacotes.PackageImportStore importacaoDeTeste(DashboardStore dashboards, DatasetStore datasets,
                                                                                  tech.integrall.archboard.core.arquivos.AssetStore assets) {
            return new tech.integrall.archboard.core.pacotes.InMemoryPackageImportStore(dashboards, datasets, assets);
        }
    }

    private ApiDeTeste() {
    }

    static WebApplicationContextRunner runner() {
        return new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ArchBoardAutoConfiguration.class))
                .withUserConfiguration(Mvc.class)
                .withBean(ScopeResolver.class, CabecalhosDeTeste::new)
                .withBean("dashboardStore", DashboardStore.class, InMemoryDashboardStore::new)
                .withBean(AuditSink.class, RecordingAuditSink::new)
                .withBean(TenantSettingStore.class, InMemoryTenantSettingStore::new)
                .withBean(DatasetStore.class, InMemoryDatasetStore::new)
                .withBean(ConnectionStore.class, InMemoryConnectionStore::new)
                .withBean(tech.integrall.archboard.core.painel.exibicao.DisplayLinkStore.class,
                        tech.integrall.archboard.core.painel.exibicao.InMemoryDisplayLinkStore::new)
                .withBean(tech.integrall.archboard.core.templates.TemplateStore.class, tech.integrall.archboard.core.templates.InMemoryTemplateStore::new)
                .withBean(tech.integrall.archboard.core.arquivos.AssetStore.class, tech.integrall.archboard.core.arquivos.InMemoryAssetStore::new)
                .withBean(ConnectionRegistry.class, () -> (t, k) -> Optional.empty());
    }

    static MockHttpServletRequestBuilder como(MockHttpServletRequestBuilder req, String tenant, String usuario, String papeis) {
        return req.header("x-teste-tenant", tenant).header("x-teste-usuario", usuario).header("x-teste-papeis", papeis)
                .contentType(MediaType.APPLICATION_JSON);
    }

    static String painel(String nome, String dataset) {
        return "{\"schemaVersion\": 1, \"name\": \"" + nome + "\", \"x-extra\": {\"manter\": true},"
                + " \"layout\": {\"mode\": \"grid\", \"columns\": 24, \"rowHeight\": 16, \"gap\": 8, \"breakpoints\": {}},"
                + " \"widgets\": [{\"id\": \"w1\", \"type\": \"kpi-card\", \"typeVersion\": 1,"
                + " \"placement\": {\"lg\": {\"x\": 0, \"y\": 0, \"w\": 6, \"h\": 3}}, \"data\": {\"dataset\": \"" + dataset + "\"}}]}";
    }
}
