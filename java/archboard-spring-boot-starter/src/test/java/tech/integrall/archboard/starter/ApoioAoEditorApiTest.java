package tech.integrall.archboard.starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tech.integrall.archboard.starter.ApiDeTeste.BASE;
import static tech.integrall.archboard.starter.ApiDeTeste.como;
import static tech.integrall.archboard.starter.ApiDeTeste.painel;

import com.jayway.jsonpath.JsonPath;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tech.integrall.archboard.core.painel.destino.TargetDirectory;
import tech.integrall.archboard.core.painel.destino.TargetOption;

/** ADR-023 pela API: gravação otimista, lista com modo e destino, parâmetros efetivos e destinos. */
class ApoioAoEditorApiTest {

    private static final String PUB = "DASH_PUBLISHER";
    private static final String AUTOR = "DASH_AUTHOR";

    /** Relógio que avança a cada leitura: cada gravação tem revisão nova, sem depender da máquina. */
    static final class Relogio extends Clock {
        private Instant agora = Instant.parse("2026-11-30T12:00:00Z");

        @Override
        public synchronized Instant instant() {
            agora = agora.plusMillis(1);
            return agora;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private interface Corpo {
        void run(MockMvc mvc) throws Exception;
    }

    private void comApi(WebApplicationContextRunner runner, Corpo c) {
        runner.withBean(Clock.class, Relogio::new).run(ctx -> {
            assertThat(ctx).hasNotFailed();
            c.run(MockMvcBuilders.webAppContextSetup(ctx).build());
        });
    }

    private void comApi(Corpo c) {
        comApi(ApiDeTeste.runner(), c);
    }

    private static void datasetFixo(MockMvc mvc, String tenant) throws Exception {
        mvc.perform(como(put(BASE + "/datasets/fixo.x"), tenant, "root", "PLATFORM_ADMIN")
                        .content("{\"name\": \"x\", \"type\": \"static\", \"scope\": {\"tenant\": \"required\"},"
                                + " \"definition\": {\"rows\": []}}"))
                .andExpect(status().isOk());
    }

    // Cenário: Revisão antiga — 409 dashboard.conflict e o rascunho não muda.
    @Test
    void gravacaoOtimistaPorETagEIfMatch() {
        comApi(mvc -> {
            datasetFixo(mvc, "t1");
            var criado = mvc.perform(como(post(BASE + "/dashboards"), "t1", "ana", AUTOR).content(painel("Vendas", "fixo.x")))
                    .andExpect(status().isCreated()).andExpect(header().exists("ETag")).andReturn().getResponse();
            String id = JsonPath.read(criado.getContentAsString(), "$.id");
            String etag = mvc.perform(como(get(BASE + "/dashboards/" + id), "t1", "ana", AUTOR))
                    .andExpect(status().isOk()).andReturn().getResponse().getHeader("ETag");
            assertThat(etag).isEqualTo(criado.getHeader("ETag")).startsWith("\"").endsWith("\"");

            // Primeira aba grava com a revisão lida e recebe a nova.
            String nova = mvc.perform(como(put(BASE + "/dashboards/" + id), "t1", "ana", AUTOR).header("If-Match", etag)
                            .content(painel("Primeira aba", "fixo.x")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.revision").isString())
                    .andReturn().getResponse().getHeader("ETag");
            assertThat(nova).isNotEqualTo(etag);

            // Segunda aba, com a revisão antiga: conflito.
            mvc.perform(como(put(BASE + "/dashboards/" + id), "t1", "bruno", AUTOR).header("If-Match", etag)
                            .content(painel("Segunda aba", "fixo.x")))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("dashboard.conflict"))
                    .andExpect(jsonPath("$.id").value(id));
            mvc.perform(como(get(BASE + "/dashboards/" + id), "t1", "ana", AUTOR))
                    .andExpect(jsonPath("$.name").value("Primeira aba"));

            // Sem If-Match, grava como antes.
            mvc.perform(como(put(BASE + "/dashboards/" + id), "t1", "ana", AUTOR).content(painel("Sem revisão", "fixo.x")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Sem revisão"));
        });
    }

    // Cenário: Lista de painéis — modo de layout e destinos da publicação ativa.
    @Test
    void listaTrazModoEDestinos() {
        comApi(mvc -> {
            datasetFixo(mvc, "t1");
            String body = mvc.perform(como(post(BASE + "/dashboards"), "t1", "ana", PUB).content(painel("Vendas", "fixo.x")))
                    .andReturn().getResponse().getContentAsString();
            String id = JsonPath.read(body, "$.id");
            mvc.perform(como(post(BASE + "/dashboards/" + id + "/releases"), "t1", "ana", PUB)
                            .content("{\"targets\": [{\"role\": \"supervisor\", \"slot\": \"home.supervisor\"}]}"))
                    .andExpect(status().isCreated());

            mvc.perform(como(get(BASE + "/dashboards"), "t1", "ana", PUB))
                    .andExpect(jsonPath("$[0].layoutMode").value("grid"))
                    .andExpect(jsonPath("$[0].activeReleaseNumber").value(1))
                    .andExpect(jsonPath("$[0].targets[0].role").value("supervisor"))
                    .andExpect(jsonPath("$[0].targets[0].slot").value("home.supervisor"));
        });
    }

    // Cenário: Autor sem administração.
    @Test
    void autorLeParametrosEfetivosMasNaoOCatalogo() {
        comApi(mvc -> {
            mvc.perform(como(get(BASE + "/settings/effective"), "t1", "ana", AUTOR))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$['editor.undo-steps']").value(100))
                    .andExpect(jsonPath("$['editor.autosave']").value("5s"))
                    .andExpect(jsonPath("$['export.image.enabled']").value(true))
                    .andExpect(jsonPath("$['widgets.enabled-types'][0]").value("*"))
                    .andExpect(jsonPath("$['assistant.model']").doesNotExist())
                    // Blueprint (ADR-023, adendo de 03/12/2026): destinos e limites das expressões.
                    .andExpect(jsonPath("$['blueprint.navigate-routes']").isArray())
                    .andExpect(jsonPath("$['publish.slots']").isArray())
                    .andExpect(jsonPath("$['blueprint.max-expression-depth']").value(32))
                    .andExpect(jsonPath("$['blueprint.max-expression-ops']").value(10000))
                    .andExpect(jsonPath("$['blueprint.max-list-size']").value(1000));
            mvc.perform(como(get(BASE + "/settings"), "t1", "ana", AUTOR)).andExpect(status().isForbidden());
            mvc.perform(como(get(BASE + "/settings/effective"), "t1", "vera", "DASH_VIEWER")).andExpect(status().isForbidden());
        });
    }

    // Cenário: Usuário só com visualização (ADR-023, adendo).
    @Test
    void leitorLeParametrosDoVisualizador() {
        comApi(mvc -> {
            mvc.perform(como(get(BASE + "/settings/viewer"), "t1", "vera", "DASH_VIEWER"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$['export.image.enabled']").value(true))
                    .andExpect(jsonPath("$['mobile.offline-cache']").value(true))
                    .andExpect(jsonPath("$['blueprint.enabled']").value(true))
                    .andExpect(jsonPath("$['blueprint.max-steps']").value(200))
                    .andExpect(jsonPath("$['blueprint.max-expression-ops']").value(10000))
                    .andExpect(jsonPath("$['blueprint.navigate-routes']").doesNotExist())
                    .andExpect(jsonPath("$['editor.undo-steps']").doesNotExist());
            mvc.perform(como(get(BASE + "/settings/effective"), "t1", "vera", "DASH_VIEWER")).andExpect(status().isForbidden());
        });
    }

    // Cenário: Busca de papel; e Sem diretório.
    @Test
    void destinosPeloDiretorioDoHospedeiro() {
        TargetDirectory diretorio = (scope, kind, q, limit) -> List.of(new TargetOption("supervisor", "Supervisor"),
                new TargetOption("gestor", "Gestor comercial")).stream().filter(o -> o.value().contains(q)).limit(limit).toList();
        comApi(ApiDeTeste.runner().withBean(TargetDirectory.class, () -> diretorio), mvc -> {
            mvc.perform(como(get(BASE + "/release-targets?kind=role&q=super"), "t1", "ana", PUB))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].value").value("supervisor"))
                    .andExpect(jsonPath("$[0].label").value("Supervisor"));
            mvc.perform(como(get(BASE + "/release-targets?kind=role"), "t1", "ana", AUTOR)).andExpect(status().isForbidden());
            mvc.perform(como(get(BASE + "/release-targets?kind=planeta"), "t1", "ana", PUB))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("request.invalid"));
        });
        comApi(mvc -> mvc.perform(como(get(BASE + "/release-targets?kind=slot"), "t1", "ana", PUB))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0)));
    }
}
