package tech.integrall.archboard.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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

/** Incorporação por iframe pela API (ADR-027, item 5, e adendo da D.5). */
class IncorporacaoApiTest {

    static final String BASE = "/api/archboard/v1";
    static final String CHAVE = EmbedTokensTest.CHAVE;

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    static class Mvc {
    }

    @TempDir
    Path web;

    private WebApplicationContextRunner runner() throws Exception {
        Files.writeString(web.resolve("embed.html"), "<!doctype html><div id=\"raiz\"></div>");
        InMemoryDashboardStore paineis = new InMemoryDashboardStore();
        EmbedTokens tokens = new EmbedTokens(CHAVE, Duration.ofMinutes(10), Clock.systemUTC());
        return new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ArchBoardAutoConfiguration.class))
                .withUserConfiguration(Mvc.class)
                .withBean(EmbedTokens.class, () -> tokens)
                .withBean(ScopeResolver.class, () -> new JwtScopeResolver(List.of(JwtScopeResolverTest.ISS), null, iss -> {
                    try {
                        return NimbusJwtDecoder.withPublicKey(JwtScopeResolverTest.CHAVE.toRSAPublicKey()).build();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }).withEmbed(tokens, new AcessoDeIncorporacao(BASE, paineis)))
                .withBean(IncorporacaoController.class)
                .withPropertyValues("ARCHBOARD_WEB_DIR=" + web)
                .withBean(PaginaDeIncorporacao.class)
                .withBean(DashboardStore.class, () -> paineis)
                .withBean(AuditSink.class, RecordingAuditSink::new)
                .withBean(TenantSettingStore.class, InMemoryTenantSettingStore::new)
                .withBean(DatasetStore.class, InMemoryDatasetStore::new)
                .withBean(ConnectionStore.class, InMemoryConnectionStore::new)
                .withBean(ConnectionRegistry.class, () -> (t, k) -> Optional.empty());
    }

    static String jwt(String... papeis) {
        return "Bearer " + JwtScopeResolverTest.token(JwtScopeResolverTest.CHAVE, b -> b.audience((String) null).claim("roles", List.of(papeis)));
    }

    static String painel(String nome) {
        return "{\"schemaVersion\": 1, \"name\": \"" + nome + "\", \"layout\": {\"mode\": \"grid\", \"columns\": 24, \"rowHeight\": 16,"
                + " \"gap\": 8, \"breakpoints\": {}}, \"widgets\": []}";
    }

    private static String publicar(MockMvc mvc, String nome) throws Exception {
        String id = JsonPath.read(mvc.perform(post(BASE + "/dashboards").header("Authorization", jwt("DASH_PUBLISHER"))
                .contentType(MediaType.APPLICATION_JSON).content(painel(nome))).andReturn().getResponse().getContentAsString(), "$.id");
        return JsonPath.read(mvc.perform(post(BASE + "/dashboards/" + id + "/releases").header("Authorization", jwt("DASH_PUBLISHER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"targets\": [{\"role\": \"DASH_VIEWER\"}]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    @Test
    void tokenSoAbreAPublicacaoAlvo() throws Exception {
        runner().run(ctx -> {
            assertThat(ctx).hasNotFailed();
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(ctx).addFilters(new CorpoRelivel(BASE), new MolduraProibida()).build();
            String alvo = publicar(mvc, "Vendas");
            String outra = publicar(mvc, "Outro");
            String resposta = mvc.perform(post(BASE + "/embed/tokens").header("Authorization", jwt("DASH_VIEWER"))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"releaseId\": \"" + alvo + "\"}"))
                    .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.releaseId").value(alvo))
                    .andReturn().getResponse().getContentAsString();
            String token = "Bearer " + JsonPath.read(resposta, "$.token");
            assertThat((String) JsonPath.read(resposta, "$.url")).startsWith("/embed?tenant=t1#t=").endsWith("&r=" + alvo);

            mvc.perform(get(BASE + "/releases/" + alvo).header("Authorization", token)).andExpect(status().isOk());
            mvc.perform(get(BASE + "/settings/viewer").header("Authorization", token)).andExpect(status().isOk());
            // Fora do alvo: 403, inclusive para o que o usuário poderia ver com o próprio JWT.
            mvc.perform(get(BASE + "/releases/" + outra).header("Authorization", token))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("embed.out-of-target"));
            mvc.perform(get(BASE + "/dashboards").header("Authorization", token)).andExpect(status().isForbidden());
            mvc.perform(get(BASE + "/me").header("Authorization", token)).andExpect(status().isForbidden());
            mvc.perform(post(BASE + "/data").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"releaseId\": \"" + outra + "\", \"widgetId\": \"w1\", \"dataset\": \"x\"}")).andExpect(status().isForbidden());
            mvc.perform(post(BASE + "/data").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"releaseId\": \"" + alvo + "\", \"widgetId\": \"w1\", \"dataset\": \"x\"}"))
                    .andExpect(result -> assertThat(result.getResponse().getStatus()).as("o pedido do alvo passa da conferência").isNotEqualTo(403));
            // Um token de incorporação não emite outro.
            mvc.perform(post(BASE + "/embed/tokens").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"releaseId\": \"" + alvo + "\"}")).andExpect(status().isForbidden());
            mvc.perform(post(BASE + "/embed/tokens").header("Authorization", jwt("DASH_VIEWER")).contentType(MediaType.APPLICATION_JSON)
                    .content("{}")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("embed.target.invalid"));
        });
    }

    // Cenário "Origem não cadastrada": frame-ancestors só com as origens do tenant.
    @Test
    void paginaComFrameAncestorsDoTenant() throws Exception {
        runner().run(ctx -> {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(ctx).addFilters(new CorpoRelivel(BASE), new MolduraProibida()).build();
            mvc.perform(get("/embed").param("tenant", "t1")).andExpect(status().isOk())
                    .andExpect(header().string("Content-Security-Policy", "frame-ancestors 'none'"))
                    .andExpect(header().string("Referrer-Policy", "no-referrer"));
            mvc.perform(put(BASE + "/settings/embed.allowed-origins").header("Authorization", jwt("DASH_ADMIN"))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"value\": [\"https://vendax.exemplo.com\"]}")).andExpect(status().isOk());
            mvc.perform(get("/embed").param("tenant", "t1"))
                    .andExpect(header().string("Content-Security-Policy", "frame-ancestors https://vendax.exemplo.com"));
            mvc.perform(get("/embed").param("tenant", "t2"))
                    .andExpect(header().string("Content-Security-Policy", "frame-ancestors 'none'"));
            // O resto do servidor não abre em iframe.
            mvc.perform(get("/config.json")).andExpect(header().string("X-Frame-Options", "DENY"));
        });
    }
}
