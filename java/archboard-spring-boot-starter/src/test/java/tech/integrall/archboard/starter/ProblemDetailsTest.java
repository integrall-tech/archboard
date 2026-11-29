package tech.integrall.archboard.starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tech.integrall.archboard.starter.ApiDeTeste.BASE;
import static tech.integrall.archboard.starter.ApiDeTeste.como;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;
import tech.integrall.archboard.core.painel.armazenamento.InMemoryDashboardStore;

/** Tarefa 6.3: todo erro da API em {@code problem+json}, com {@code code} estável e sem detalhe interno. */
class ProblemDetailsTest {

    @Test
    void erroDeCadaTipoSaiComoProblemJson() {
        ApiDeTeste.runner().run(ctx -> {
            assertThat(ctx).hasNotFailed();
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(ctx).build();
            // 401 sem identidade
            mvc.perform(get(BASE + "/dashboards"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(401))
                    .andExpect(jsonPath("$.code").value("scope.unauthenticated"))
                    .andExpect(jsonPath("$.title").isString())
                    .andExpect(jsonPath("$.instance").value(BASE + "/dashboards"));
            // 400 corpo ilegível
            mvc.perform(como(post(BASE + "/data"), "t1", "ana", "DASH_AUTHOR").content("{ quebrado"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("request.invalid"));
            // 404 com os valores citados como extensões
            mvc.perform(como(get(BASE + "/dashboards/nao-existe"), "t1", "ana", "DASH_AUTHOR"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.id").value("nao-existe"))
                    .andExpect(jsonPath("$.detail").value("O recurso dashboard nao-existe não existe."));
        });
    }

    @Test
    void recusaDePermissaoAvisaOsOuvintes() {
        java.util.List<String> avisos = new java.util.concurrent.CopyOnWriteArrayList<>();
        ApiDeTeste.runner()
                .withBean(tech.integrall.archboard.core.permissao.AccessDeniedListener.class,
                        () -> (path, action, type) -> avisos.add(action + " " + type + " " + path))
                .run(ctx -> {
                    MockMvc mvc = MockMvcBuilders.webAppContextSetup(ctx).build();
                    mvc.perform(como(post(BASE + "/dashboards"), "t1", "vera", "DASH_VIEWER").content("{}"))
                            .andExpect(status().isForbidden());
                    assertThat(avisos).containsExactly("EDIT DASHBOARD " + BASE + "/dashboards");
                });
    }

    @Test
    void falhaInesperadaResponde500SemVazarDetalhe() {
        ApiDeTeste.runner()
                .withAllowBeanDefinitionOverriding(true)
                .withBean("dashboardStore", DashboardStore.class, () -> new FalhaNoBanco())
                .run(ctx -> {
                    MockMvc mvc = MockMvcBuilders.webAppContextSetup(ctx).build();
                    mvc.perform(como(get(BASE + "/dashboards"), "t1", "ana", "DASH_AUTHOR"))
                            .andExpect(status().isInternalServerError())
                            .andExpect(jsonPath("$.code").value("internal.error"))
                            .andExpect(content().string(org.hamcrest.Matchers.not(
                                    org.hamcrest.Matchers.containsString("senha=segredo"))));
                });
    }

    /** Armazenamento que falha com mensagem que não pode chegar ao cliente. */
    static final class FalhaNoBanco extends java.lang.Object implements DashboardStore {
        private final InMemoryDashboardStore delegado = new InMemoryDashboardStore();

        @Override
        public java.util.List<tech.integrall.archboard.core.painel.armazenamento.DashboardDraft> list(String tenantId) {
            throw new IllegalStateException("conexão recusada: jdbc:postgresql://db?senha=segredo");
        }

        @Override
        public tech.integrall.archboard.core.painel.armazenamento.DashboardDraft insert(String t, tech.integrall.archboard.core.painel.armazenamento.DashboardDraft d) {
            return delegado.insert(t, d);
        }

        @Override
        public java.util.Optional<tech.integrall.archboard.core.painel.armazenamento.DashboardDraft> find(String t, String id) {
            return delegado.find(t, id);
        }

        @Override
        public java.util.Optional<tech.integrall.archboard.core.painel.armazenamento.DashboardDraft> update(String t, tech.integrall.archboard.core.painel.armazenamento.DashboardDraft d) {
            return delegado.update(t, d);
        }

        @Override
        public boolean delete(String t, String id) {
            return delegado.delete(t, id);
        }

        @Override
        public tech.integrall.archboard.core.painel.armazenamento.DashboardVersion addVersion(String t, tech.integrall.archboard.core.painel.armazenamento.DashboardVersion v) {
            return delegado.addVersion(t, v);
        }

        @Override
        public java.util.List<tech.integrall.archboard.core.painel.armazenamento.DashboardVersion> versions(String t, String id) {
            return delegado.versions(t, id);
        }

        @Override
        public java.util.Optional<tech.integrall.archboard.core.painel.armazenamento.DashboardVersion> version(String t, String id, int n) {
            return delegado.version(t, id, n);
        }

        @Override
        public tech.integrall.archboard.core.painel.armazenamento.DashboardRelease addRelease(String t, tech.integrall.archboard.core.painel.armazenamento.DashboardRelease r) {
            return delegado.addRelease(t, r);
        }

        @Override
        public java.util.Optional<tech.integrall.archboard.core.painel.armazenamento.DashboardRelease> release(String t, String id) {
            return delegado.release(t, id);
        }

        @Override
        public java.util.List<tech.integrall.archboard.core.painel.armazenamento.DashboardRelease> releases(String t, String id) {
            return delegado.releases(t, id);
        }

        @Override
        public boolean activateRelease(String t, String d, String r) {
            return delegado.activateRelease(t, d, r);
        }

        @Override
        public java.util.List<tech.integrall.archboard.core.painel.armazenamento.DashboardRelease> activeReleasesFor(String t, String s, String u, java.util.Set<String> roles) {
            return delegado.activeReleasesFor(t, s, u, roles);
        }
    }
}
