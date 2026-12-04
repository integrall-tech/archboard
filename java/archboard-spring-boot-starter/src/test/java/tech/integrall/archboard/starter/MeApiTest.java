package tech.integrall.archboard.starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tech.integrall.archboard.starter.ApiDeTeste.BASE;
import static tech.integrall.archboard.starter.ApiDeTeste.como;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Escopo de quem chama (ADR-027, item 6), nos dois modos. */
class MeApiTest {

    @Test
    void escopoResolvidoEPapeisReconhecidos() {
        ApiDeTeste.runner().run(ctx -> {
            assertThat(ctx).hasNotFailed();
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(ctx).build();
            mvc.perform(como(get(BASE + "/me"), "t1", "ana", "DASH_AUTHOR,erp-vendas"))
                    .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.tenantId").value("t1"))
                    .andExpect(jsonPath("$.userId").value("ana"))
                    .andExpect(jsonPath("$.roles[0]").value("DASH_AUTHOR"))
                    .andExpect(jsonPath("$.unrecognizedRoles[0]").value("erp-vendas"))
                    .andExpect(jsonPath("$.recognizedRoles.length()").value(6));
            mvc.perform(get(BASE + "/me")).andExpect(status().isUnauthorized());
        });
    }
}
