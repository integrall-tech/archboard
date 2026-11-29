package tech.integrall.archboard.exemplo;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Critério de pronto do add-core-foundation: a aplicação de exemplo embarca o starter e serve o painel
 * fixo pela API, com dados de dois tenants e cada vendedor vendo só a própria carteira (proposal,
 * "Saída verificável"). Tudo pela API HTTP, contra PostgreSQL 15.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ExemploPelaApiTest {

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:15-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final String API = "/api/archboard/v1";
    private static final String PERIODO = "{\"periodo\": {\"inicio\": \"2026-11-01\", \"fim\": \"2026-11-30\"}}";

    @Autowired
    MockMvc mvc;

    private static MockHttpServletRequestBuilder com(String token, MockHttpServletRequestBuilder r) {
        return r.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private String publicacaoNoSlot(String token) throws Exception {
        String body = mvc.perform(com(token, get(API + "/releases").param("slot", CargaInicial.SLOT)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private MockHttpServletRequestBuilder dados(String token, String release, String widget, String dataset, String params) {
        return com(token, post(API + "/data")).content("{\"releaseId\": \"" + release + "\", \"widgetId\": \"" + widget
                + "\", \"dataset\": \"" + dataset + "\"" + (params == null ? "" : ", \"params\": " + params) + "}");
    }

    @Test
    void gestorVeORankingDoProtipoComOsSeisVendedores() throws Exception {
        String r = publicacaoNoSlot("aurora-gestor");

        mvc.perform(dados("aurora-gestor", r, "w7", "vendas.por-vendedor", PERIODO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows.length()").value(6))
                .andExpect(jsonPath("$.rows[0].vendedor").value("Ana Prado"))
                .andExpect(jsonPath("$.rows[0].total").value(184320))
                .andExpect(jsonPath("$.rows[5].vendedor").value("Fábio Lins"))
                .andExpect(jsonPath("$.fields[1].unit").value("BRL"));
    }

    @Test
    void familiasSomamOFaturamentoDoPrototipo() throws Exception {
        String r = publicacaoNoSlot("aurora-gestor");

        mvc.perform(dados("aurora-gestor", r, "w6", "vendas.por-familia", PERIODO))
                .andExpect(jsonPath("$.rows[0].familia").value("Bebidas"))
                .andExpect(jsonPath("$.rows[0].valor").value(436662))
                .andExpect(jsonPath("$.rows.length()").value(5));
    }

    @Test
    void cadaVendedorVeSoAPropriaCarteira() throws Exception {
        String r = publicacaoNoSlot("aurora-ana");

        mvc.perform(dados("aurora-ana", r, "w7", "vendas.por-vendedor", PERIODO))
                .andExpect(jsonPath("$.rows.length()").value(1))
                .andExpect(jsonPath("$.rows[0].vendedor").value("Ana Prado"));
        mvc.perform(dados("aurora-bruno", r, "w7", "vendas.por-vendedor", PERIODO))
                .andExpect(jsonPath("$.rows.length()").value(1))
                .andExpect(jsonPath("$.rows[0].vendedor").value("Bruno Tavares"));
        mvc.perform(dados("aurora-estagiario", r, "w7", "vendas.por-vendedor", PERIODO))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("data.scope.attribute-missing"));
    }

    @Test
    void doisTenantsComOMesmoPainelNaoCruzam() throws Exception {
        String aurora = publicacaoNoSlot("aurora-gestor");
        String boreal = publicacaoNoSlot("boreal-gestor");

        mvc.perform(dados("boreal-gestor", boreal, "w7", "vendas.por-vendedor", PERIODO))
                .andExpect(jsonPath("$.rows.length()").value(2))
                .andExpect(jsonPath("$.rows[0].vendedor").value("Zeca Boreal"));
        mvc.perform(dados("boreal-zeca", boreal, "w7", "vendas.por-vendedor", PERIODO))
                .andExpect(jsonPath("$.rows.length()").value(1));
        mvc.perform(dados("boreal-gestor", aurora, "w7", "vendas.por-vendedor", PERIODO))
                .andExpect(status().isNotFound());
        mvc.perform(dados("aurora-gestor", aurora, "w8", "metas.supervisor", null))
                .andExpect(jsonPath("$.rows.length()").value(4))
                .andExpect(jsonPath("$.rows[0].supervisor").value("Equipe Norte"));
        mvc.perform(dados("boreal-gestor", boreal, "w8", "metas.supervisor", null))
                .andExpect(jsonPath("$.rows[0].supervisor").value("Equipe Única"));
    }

    @Test
    void recusas() throws Exception {
        String r = publicacaoNoSlot("aurora-gestor");

        mvc.perform(dados("aurora-ana", r, "w7", "vendas.por-vendedor",
                        "{\"periodo\": {\"inicio\": \"2026-11-01\", \"fim\": \"2026-11-30\"}, \"tenantId\": \"boreal\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("data.param.reserved"));
        mvc.perform(dados("aurora-ana", r, "w7", "vendas.por-familia", PERIODO))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("data.dataset.not-referenced"));
        mvc.perform(post(API + "/data").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(com("aurora-gestor", get(API + "/releases").param("slot", CargaInicial.SLOT))
                        .header("x-tenant-id", "boreal"))
                .andExpect(jsonPath("$.id").value(r));
    }
}
