package tech.integrall.archboard.starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tech.integrall.archboard.starter.ApiDeTeste.BASE;
import static tech.integrall.archboard.starter.ApiDeTeste.como;
import static tech.integrall.archboard.starter.ApiDeTeste.painel;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tech.integrall.archboard.core.agenda.DashboardRenderer;
import tech.integrall.archboard.core.agenda.DeliveryChannel;
import tech.integrall.archboard.core.agenda.DeliveryResult;
import tech.integrall.archboard.core.agenda.DeliveryStore;
import tech.integrall.archboard.core.agenda.InMemoryDeliveryStore;
import tech.integrall.archboard.core.agenda.InMemoryScheduleStore;
import tech.integrall.archboard.core.agenda.RecipientDirectory;
import tech.integrall.archboard.core.agenda.RecipientGroup;
import tech.integrall.archboard.core.agenda.RenderTicketService;
import tech.integrall.archboard.core.agenda.RenderedFile;
import tech.integrall.archboard.core.agenda.ScheduleStore;
import tech.integrall.archboard.core.agenda.UserScopeResolver;
import tech.integrall.archboard.core.escopo.Scope;

/** Tarefas 4.1, 4.2 e 2.5 (ADR-031): rotas da agenda, disponibilidade e tíquete de desenho pela API. */
class AgendaApiTest {

    private static final String PUB = "DASH_PUBLISHER";

    private interface Corpo {
        void run(MockMvc mvc, org.springframework.context.ApplicationContext ctx) throws Exception;
    }

    static WebApplicationContextRunner comAgenda() {
        return ApiDeTeste.runner()
                .withPropertyValues("archboard.schedule.available=true", "archboard.tenant-defaults.schedule.enabled=true",
                        "archboard.tenant-defaults.schedule.open-url=https://erp.exemplo/paineis/{dashboardId}")
                .withBean(ScheduleStore.class, InMemoryScheduleStore::new)
                .withBean(DeliveryStore.class, InMemoryDeliveryStore::new)
                .withBean(RecipientDirectory.class, () -> new RecipientDirectory() {
                    @Override
                    public List<RecipientGroup> groups(String tenantId) {
                        return List.of(new RecipientGroup("rev-a", "Revenda A"), new RecipientGroup("rev-b", "Revenda B"));
                    }

                    @Override
                    public List<String> members(String tenantId, String groupId) {
                        return List.of();
                    }
                })
                .withBean(UserScopeResolver.class, () -> (t, u) -> Optional.empty())
                .withBean(DeliveryChannel.class, () -> new DeliveryChannel() {
                    @Override
                    public String key() {
                        return "email";
                    }

                    @Override
                    public String name() {
                        return "E-mail";
                    }

                    @Override
                    public DeliveryResult deliver(tech.integrall.archboard.core.agenda.Delivery d) {
                        return DeliveryResult.sent(d.recipients().size());
                    }
                })
                .withBean(DashboardRenderer.class, () -> r -> new RenderedFile(new byte[0], "image/png"));
    }

    private static void com(WebApplicationContextRunner runner, Corpo c) {
        runner.run(ctx -> {
            assertThat(ctx).hasNotFailed();
            c.run(MockMvcBuilders.webAppContextSetup(ctx).build(), ctx);
        });
    }

    private static String publicado(MockMvc mvc, boolean publicar) throws Exception {
        mvc.perform(como(put(BASE + "/datasets/fixo.x"), "t1", "root", "PLATFORM_ADMIN")
                        .content("{\"name\": \"x\", \"type\": \"static\", \"scope\": {\"tenant\": \"required\"},"
                                + " \"definition\": {\"rows\": [{\"total\": 10}]}}"))
                .andExpect(status().isOk());
        String id = JsonPath.read(mvc.perform(como(post(BASE + "/dashboards"), "t1", "ana", PUB).content(painel("Devoluções", "fixo.x")))
                .andReturn().getResponse().getContentAsString(), "$.id");
        if (publicar) {
            mvc.perform(como(post(BASE + "/dashboards/" + id + "/releases"), "t1", "ana", PUB).content("{}"))
                    .andExpect(status().isCreated());
        }
        return id;
    }

    private static String agenda(String dashboardId) {
        return "{\"dashboardId\": \"" + dashboardId + "\", \"frequency\": \"weekly\", \"dayOfWeek\": \"monday\","
                + " \"time\": \"07:00\", \"format\": \"pdf\", \"groups\": [\"rev-a\", \"rev-b\"], \"channel\": \"email\"}";
    }

    @Test
    void cadastroCompletoPeloPublicador() {
        com(comAgenda(), (mvc, ctx) -> {
            String d = publicado(mvc, true);
            mvc.perform(como(get(BASE + "/schedules/options"), "t1", "ana", PUB)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.groups[1].id").value("rev-b"))
                    .andExpect(jsonPath("$.channels[0].key").value("email"))
                    .andExpect(jsonPath("$.formats[1]").value("pdf"))
                    .andExpect(jsonPath("$.timezone").value("America/Sao_Paulo"));

            String criada = mvc.perform(como(post(BASE + "/schedules"), "t1", "ana", PUB).content(agenda(d)))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.dayOfWeek").value("monday"))
                    .andExpect(jsonPath("$.active").value(true)).andExpect(jsonPath("$.nextRunAt").exists())
                    .andReturn().getResponse().getContentAsString();
            String id = JsonPath.read(criada, "$.id");
            String uma = BASE + "/schedules/" + id;

            mvc.perform(como(get(BASE + "/schedules?dashboardId=" + d), "t1", "ana", PUB)).andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].id").value(id));
            mvc.perform(como(post(uma + "/pause"), "t1", "ana", PUB)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.active").value(false)).andExpect(jsonPath("$.nextRunAt").doesNotExist());
            mvc.perform(como(post(uma + "/resume"), "t1", "ana", PUB)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.active").value(true));
            mvc.perform(como(put(uma), "t1", "ana", PUB).content("{\"frequency\": \"monthly\", \"dayOfMonth\": 0,"
                            + " \"time\": \"18:00\", \"format\": \"png\", \"groups\": [\"rev-a\"], \"channel\": \"email\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.dayOfMonth").value(0));
            mvc.perform(como(get(uma + "/deliveries"), "t1", "ana", PUB)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));
            // Código de detalhe no histórico (ADR-031, adendo de 22/12/2026, item 4).
            java.time.Instant t0 = java.time.Instant.parse("2026-12-22T10:00:00Z");
            ctx.getBean(DeliveryStore.class).append(new tech.integrall.archboard.core.agenda.DeliveryRecord("h1", "t1", id, t0, t0,
                    t0.plusSeconds(3), null, null, "rev-a", 2, 1, tech.integrall.archboard.core.agenda.DeliveryStatus.FAILED,
                    "render.widget-failed", "f".repeat(64), null, "widget.needs-config"));
            mvc.perform(como(get(uma + "/deliveries"), "t1", "ana", PUB)).andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].errorCode").value("render.widget-failed"))
                    .andExpect(jsonPath("$[0].detailCode").value("widget.needs-config"));

            // Validação com código estável e o campo.
            mvc.perform(como(post(BASE + "/schedules"), "t1", "ana", PUB).content(agenda(d).replace("rev-b", "rev-z")))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("schedule.group.unknown"))
                    .andExpect(jsonPath("$.group").value("rev-z"));

            // Cenário: Autor sem permissão de agendar.
            mvc.perform(como(post(BASE + "/schedules"), "t1", "abel", "DASH_AUTHOR").content(agenda(d)))
                    .andExpect(status().isForbidden());
            // Cenário: Agenda de outro tenant.
            mvc.perform(como(get(uma), "t2", "bia", PUB)).andExpect(status().isNotFound());
            mvc.perform(como(delete(uma), "t2", "bia", PUB)).andExpect(status().isNotFound());

            mvc.perform(como(delete(uma), "t1", "ana", PUB)).andExpect(status().isNoContent());
            mvc.perform(como(get(uma), "t1", "ana", PUB)).andExpect(status().isNotFound());
            assertThat(ctx.getBean(ScheduleStore.class).countActive("t1")).isZero();
        });
    }

    // Tarefa 4.2: /settings/effective informa a disponibilidade.
    @Test
    void disponibilidadeNosParametrosEfetivos() {
        com(comAgenda(), (mvc, ctx) -> mvc.perform(como(get(BASE + "/settings/effective"), "t1", "ana", PUB))
                .andExpect(status().isOk()).andExpect(jsonPath("$['schedule.enabled']").value(true)));
        // Sem as interfaces do hospedeiro: indisponível, e as rotas respondem 501.
        com(ApiDeTeste.runner().withPropertyValues("archboard.schedule.available=true",
                "archboard.tenant-defaults.schedule.enabled=true"), (mvc, ctx) -> {
            mvc.perform(como(get(BASE + "/settings/effective"), "t1", "ana", PUB))
                    .andExpect(status().isOk()).andExpect(jsonPath("$['schedule.enabled']").value(false));
            mvc.perform(como(get(BASE + "/schedules/options"), "t1", "ana", PUB))
                    .andExpect(status().isNotImplemented()).andExpect(jsonPath("$.code").value("schedule.unavailable"));
        });
        // Desligado no tenant: 403.
        com(comAgenda().withPropertyValues("archboard.tenant-defaults.schedule.enabled=false"), (mvc, ctx) -> {
            mvc.perform(como(get(BASE + "/settings/effective"), "t1", "ana", PUB))
                    .andExpect(jsonPath("$['schedule.enabled']").value(false));
            mvc.perform(como(get(BASE + "/schedules/options"), "t1", "ana", PUB))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("schedule.disabled"));
        });
    }

    // Tarefa 2.5: spec "Tíquete de desenho" (cenários "Tíquete em outra rota" e "Tíquete usado depois do desenho").
    @Test
    void tiqueteSoNasRotasDeExibicaoEEnquantoValido() {
        com(comAgenda(), (mvc, ctx) -> {
            String d = publicado(mvc, true);
            String release = JsonPath.read(mvc.perform(como(get(BASE + "/dashboards/" + d + "/releases"), "t1", "ana", PUB))
                    .andReturn().getResponse().getContentAsString(), "$[0].id");
            RenderTicketService tiquetes = ctx.getBean(RenderTicketService.class);
            String t = tiquetes.issue("t1", release, new Scope("t1", "a1", Set.of("DASH_VIEWER"), Map.of()), Duration.ofSeconds(60));
            String render = "Render " + t;

            mvc.perform(get(BASE + "/display/release").header("Authorization", render)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(release));
            mvc.perform(get(BASE + "/display/settings").header("Authorization", render)).andExpect(status().isOk());
            mvc.perform(post(BASE + "/display/data").header("Authorization", render).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"widgetId\": \"w1\", \"dataset\": \"fixo.x\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.rows[0].total").value(10));

            // Outras rotas recusam o tíquete, mesmo com os cabeçalhos de escopo.
            mvc.perform(como(get(BASE + "/dashboards"), "t1", "ana", PUB).header("Authorization", render))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("scope.unauthenticated"));
            // Imagens: o tíquete vale, mas só para os arquivos da publicação (teste abaixo); este não está nela.
            mvc.perform(get(BASE + "/display/assets/x").header("Authorization", render)).andExpect(status().isNotFound());

            tiquetes.revoke(t);
            mvc.perform(post(BASE + "/display/data").header("Authorization", render).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"widgetId\": \"w1\", \"dataset\": \"fixo.x\"}")).andExpect(status().isUnauthorized());
            mvc.perform(get(BASE + "/display/release").header("Authorization", "Render inventado")).andExpect(status().isUnauthorized());
        });
    }

    // ADR-031, adendo de 22/12/2026, item 3: spec "Tíquete de desenho", cenários "Imagem da publicação" e "Arquivo fora
    // da publicação".
    @Test
    void tiqueteLeSoAsImagensDaPublicacao() {
        com(comAgenda(), (mvc, ctx) -> {
            byte[] png = ArquivosApiTest.PNG;
            String logo = JsonPath.read(mvc.perform(como(post(BASE + "/assets").param("name", "logo.png"), "t1", "ana", PUB)
                    .contentType(MediaType.APPLICATION_OCTET_STREAM).content(png)).andReturn().getResponse().getContentAsString(), "$.id");
            String outro = JsonPath.read(mvc.perform(como(post(BASE + "/assets").param("name", "outro.png"), "t1", "ana", PUB)
                    .contentType(MediaType.APPLICATION_OCTET_STREAM).content(png)).andReturn().getResponse().getContentAsString(), "$.id");
            String doc = "{\"schemaVersion\": 1, \"name\": \"Com logo\","
                    + " \"layout\": {\"mode\": \"grid\", \"columns\": 24, \"rowHeight\": 16, \"gap\": 8, \"breakpoints\": {}},"
                    + " \"widgets\": [{\"id\": \"w1\", \"type\": \"image\", \"typeVersion\": 1,"
                    + " \"placement\": {\"lg\": {\"x\": 0, \"y\": 0, \"w\": 6, \"h\": 3}}, \"props\": {\"asset\": \"" + logo + "\"}}]}";
            String d = JsonPath.read(mvc.perform(como(post(BASE + "/dashboards"), "t1", "ana", PUB).content(doc))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
            String release = JsonPath.read(mvc.perform(como(post(BASE + "/dashboards/" + d + "/releases"), "t1", "ana", PUB).content("{}"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
            RenderTicketService tiquetes = ctx.getBean(RenderTicketService.class);
            String t = tiquetes.issue("t1", release, new Scope("t1", "a1", Set.of("DASH_VIEWER"), Map.of()), Duration.ofSeconds(60));

            mvc.perform(get(BASE + "/display/assets/" + logo).header("Authorization", "Render " + t)).andExpect(status().isOk())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().bytes(png));
            mvc.perform(get(BASE + "/display/assets/" + outro).header("Authorization", "Render " + t)).andExpect(status().isNotFound());
            tiquetes.revoke(t);
            mvc.perform(get(BASE + "/display/assets/" + logo).header("Authorization", "Render " + t)).andExpect(status().isUnauthorized());
        });
    }
}
