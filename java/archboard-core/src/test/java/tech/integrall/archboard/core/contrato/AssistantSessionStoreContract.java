package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.assistente.AssistantSessionStore;
import tech.integrall.archboard.core.assistente.AssistantSessionStore.Draft;
import tech.integrall.archboard.core.assistente.AssistantSessionStore.Message;
import tech.integrall.archboard.core.assistente.AssistantSessionStore.Session;

/**
 * Suíte de contrato do {@link AssistantSessionStore} (ADR-009, adendo de 03/12/2026, item 11). Toda implementação,
 * a padrão e a do hospedeiro, estende esta classe e fornece o armazenamento.
 */
public abstract class AssistantSessionStoreContract {

    protected static final String TENANT_A = "tenant-a";
    protected static final String TENANT_B = "tenant-b";

    /** Instantes truncados em microssegundos: é a precisão do PostgreSQL. */
    private static final Instant T0 = Instant.parse("2026-12-03T10:00:00Z");

    private AssistantSessionStore store;

    /** Armazenamento vazio. */
    protected abstract AssistantSessionStore emptyStore();

    @BeforeEach
    void prepararArmazenamento() {
        store = emptyStore();
    }

    private static Session sessao(String id, String dashboardId, String userId, Instant at) {
        return new Session(id, TENANT_A, dashboardId, userId, at, "[{\"type\":\"kpi-card\"}]");
    }

    @Test
    void sessaoIsoladaPorTenantEAMaisRecenteDoUsuarioNoPainel() {
        store.insert(TENANT_A, sessao("s1", "d1", "ana", T0));
        store.insert(TENANT_A, sessao("s2", "d1", "ana", T0.plusSeconds(60)));
        store.insert(TENANT_A, sessao("s3", "d1", "bia", T0.plusSeconds(120)));
        store.insert(TENANT_A, sessao("s4", "d2", "ana", T0.plusSeconds(180)));
        assertThat(store.find(TENANT_A, "s1")).get().extracting(Session::widgetTypesJson).isEqualTo("[{\"type\":\"kpi-card\"}]");
        assertThat(store.find(TENANT_B, "s1")).isEmpty();
        assertThat(store.latest(TENANT_A, "d1", "ana")).get().extracting(Session::id).isEqualTo("s2");
        assertThat(store.latest(TENANT_B, "d1", "ana")).isEmpty();
    }

    @Test
    void falasNaOrdemEIsoladasPorTenant() {
        store.insert(TENANT_A, sessao("s1", "d1", "ana", T0));
        store.appendMessage(TENANT_A, new Message("m1", "s1", "user", "Adicione um medidor", T0.plusSeconds(1)));
        store.appendMessage(TENANT_A, new Message("m2", "s1", "assistant", "Proponho um medidor.", T0.plusSeconds(2)));
        assertThat(store.messages(TENANT_A, "s1")).extracting(Message::id).containsExactly("m1", "m2");
        assertThat(store.messages(TENANT_B, "s1")).isEmpty();
    }

    @Test
    void mesmoInstanteMantemAOrdemDeGravacao() {
        store.insert(TENANT_A, sessao("s1", "d1", "ana", T0));
        for (String id : new String[] {"m-z", "m-a", "m-m"}) {
            store.appendMessage(TENANT_A, new Message(id, "s1", "user", id, T0));
        }
        for (String id : new String[] {"r-z", "r-a"}) {
            store.insertDraft(TENANT_A, new Draft(id, "s1", id, "{}", T0, null, null));
        }
        assertThat(store.messages(TENANT_A, "s1")).extracting(Message::id).containsExactly("m-z", "m-a", "m-m");
        assertThat(store.drafts(TENANT_A, "s1")).extracting(Draft::id).containsExactly("r-z", "r-a");
    }

    @Test
    void rascunhoDecididoUmaVezSo() {
        store.insert(TENANT_A, sessao("s1", "d1", "ana", T0));
        store.insertDraft(TENANT_A, new Draft("r1", "s1", "Medidor", "{\"ops\":[]}", T0.plusSeconds(3), null, null));
        store.insertDraft(TENANT_A, new Draft("r2", "s1", "Ranking", "{\"ops\":[]}", T0.plusSeconds(4), null, null));
        assertThat(store.drafts(TENANT_A, "s1")).extracting(Draft::id).containsExactly("r1", "r2");
        assertThat(store.findDraft(TENANT_B, "s1", "r1")).isEmpty();
        assertThat(store.findDraft(TENANT_A, "s9", "r1")).isEmpty();

        assertThat(store.decide(TENANT_A, "s1", "r1", Draft.ACCEPTED, T0.plusSeconds(10))).get()
                .satisfies(d -> {
                    assertThat(d.decision()).isEqualTo(Draft.ACCEPTED);
                    assertThat(d.decidedAt()).isEqualTo(T0.plusSeconds(10));
                });
        assertThat(store.decide(TENANT_A, "s1", "r1", Draft.DISCARDED, T0.plusSeconds(11))).isEmpty();
        assertThat(store.decide(TENANT_B, "s1", "r2", Draft.DISCARDED, T0.plusSeconds(11))).isEmpty();
        assertThat(store.findDraft(TENANT_A, "s1", "r1")).get().extracting(Draft::decision).isEqualTo(Draft.ACCEPTED);
        assertThat(store.findDraft(TENANT_A, "s1", "r2")).get().extracting(Draft::pending).isEqualTo(true);
    }
}
