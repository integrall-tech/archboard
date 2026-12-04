package tech.integrall.archboard.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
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
import tech.integrall.archboard.starter.ArchBoardAutoConfiguration;

/** A API do starter atrás do escopo por JWT (ADR-027): 401 sem token válido; com ele, o tenant é o do token. */
class ServidorApiTest {

    static final String BASE = "/api/archboard/v1";

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    static class Mvc {
    }

    private WebApplicationContextRunner runner() {
        return new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ArchBoardAutoConfiguration.class))
                .withUserConfiguration(Mvc.class)
                .withBean(ScopeResolver.class, () -> new JwtScopeResolver(List.of(JwtScopeResolverTest.ISS), "archboard", iss -> {
                    try {
                        return NimbusJwtDecoder.withPublicKey(JwtScopeResolverTest.CHAVE.toRSAPublicKey()).build();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }))
                .withBean(DashboardStore.class, InMemoryDashboardStore::new)
                .withBean(AuditSink.class, RecordingAuditSink::new)
                .withBean(TenantSettingStore.class, InMemoryTenantSettingStore::new)
                .withBean(DatasetStore.class, InMemoryDatasetStore::new)
                .withBean(ConnectionStore.class, InMemoryConnectionStore::new)
                .withBean(ConnectionRegistry.class, () -> (t, k) -> Optional.empty());
    }

    // A aplicação web lê o provedor OIDC antes do login (ADR-027, item 3): sem token e sem segredo.
    @Test
    void configuracaoDaAplicacaoSemToken() {
        runner().withBean(ConfiguracaoDaAplicacao.class)
                .withPropertyValues("archboard.server.oidc.issuer=https://login.exemplo.com/realms/integrall",
                        "archboard.server.oidc.client-id=archboard-web")
                .run(ctx -> MockMvcBuilders.webAppContextSetup(ctx).build().perform(get("/config.json"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.apiBaseUrl").value("/api/archboard/v1"))
                        .andExpect(jsonPath("$.oidc.issuer").value("https://login.exemplo.com/realms/integrall"))
                        .andExpect(jsonPath("$.oidc.clientId").value("archboard-web")));
    }

    @Test
    void tokenValidoEntraEInvalidoE401() {
        runner().run(ctx -> {
            assertThat(ctx).hasNotFailed();
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(ctx).build();
            String ana = JwtScopeResolverTest.token(JwtScopeResolverTest.CHAVE, b -> { });
            String outroTenant = JwtScopeResolverTest.token(JwtScopeResolverTest.CHAVE, b -> b.claim("tenant", "t2"));
            mvc.perform(post(BASE + "/dashboards").header("Authorization", "Bearer " + ana).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"schemaVersion\": 1, \"name\": \"Vendas\", \"layout\": {\"mode\": \"grid\", \"columns\": 24,"
                                    + " \"rowHeight\": 16, \"gap\": 8, \"breakpoints\": {}}, \"widgets\": []}"))
                    .andExpect(status().isCreated());
            mvc.perform(get(BASE + "/dashboards").header("Authorization", "Bearer " + ana))
                    .andExpect(status().isOk()).andExpect(jsonPath("$[0].name").value("Vendas"));
            // Isolamento: o mesmo usuário com outro tenant no token não vê o painel.
            mvc.perform(get(BASE + "/dashboards").header("Authorization", "Bearer " + outroTenant))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
            mvc.perform(get(BASE + "/dashboards")).andExpect(status().isUnauthorized());
            mvc.perform(get(BASE + "/dashboards").header("Authorization", "Bearer "
                            + JwtScopeResolverTest.token(JwtScopeResolverTest.OUTRA, b -> { })))
                    .andExpect(status().isUnauthorized());
        });
    }
}
