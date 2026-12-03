package tech.integrall.archboard.core.assistente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinition;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinitions;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Ferramentas do agente presas a uma mensagem (add-design-assistant, 1.2; ADR-009). */
class AssistantToolboxTest {

    static final JsonMapper JSON = JsonMapper.builder().build();

    static DatasetDefinition dataset(String key) {
        return DatasetDefinitions.parse(JSON.readTree("""
                {"key": "%s", "name": "Metas", "type": "static", "scope": {"tenant": "required"},
                 "params": [{"name": "periodo", "type": "dateRange", "required": true}],
                 "output": [{"field": "realizado", "type": "number", "role": "measure", "unit": "BRL"},
                            {"field": "meta", "type": "number", "role": "measure", "unit": "BRL"}],
                 "definition": {"rows": [{"realizado": 81, "meta": 100}]}}""".formatted(key)), false, null);
    }

    final List<AssistantEvent> eventos = new ArrayList<>();
    final AtomicInteger seq = new AtomicInteger();

    AssistantToolbox.Builder base() {
        return AssistantToolbox.builder()
                .widgetTypes(PatchValidatorTest.catalogo())
                .datasets(List.of(dataset("metas.supervisor"), dataset("vendas.total")))
                .dashboard(PatchValidatorTest.painel("grid"))
                .selection(List.of("w1"))
                .validator(new PatchValidator(new DashboardFormat()))
                .budget(new AssistantToolbox.Budget(20_000, 12))
                .events(eventos::add)
                .draftIds(() -> "r" + seq.incrementAndGet());
    }

    @Test
    void proporMostrarEPerguntarEmitemOsEventosDoNucleo() {
        AssistantToolbox t = base().build();
        JsonNode ok = t.proposePatch(PatchValidatorTest.patch("[" + PatchValidatorTest.MEDIDOR.formatted(6, 0, "metas.supervisor") + "]"));
        assertThat(ok.path("ok").asBoolean()).isTrue();
        assertThat(ok.path("draftId").asString()).isEqualTo("r1");
        assertThat(t.renderDraft("r1").path("ok").asBoolean()).isTrue();
        assertThat(t.renderDraft("r9").path("error").asString()).isEqualTo("draft-not-found");
        t.askUser("Qual período?");
        assertThat(eventos).filteredOn(e -> !(e instanceof AssistantEvent.Tool)).satisfiesExactly(
                e -> assertThat(e).isInstanceOfSatisfying(AssistantEvent.Draft.class, d -> {
                    assertThat(d.draftId()).isEqualTo("r1");
                    assertThat(d.summary()).isEqualTo("teste");
                }),
                e -> assertThat(e).isEqualTo(new AssistantEvent.Question("Qual período?")));
        assertThat(eventos).filteredOn(e -> e instanceof AssistantEvent.Tool).extracting(e -> ((AssistantEvent.Tool) e).status())
                .containsExactly("started", "finished", "started", "finished", "started", "failed", "started", "finished");
        assertThat(t.drafts()).hasSize(1);
        assertThat(t.toolCalls()).isEqualTo(4);
    }

    // Cenário: Dataset inexistente — o erro volta ao agente, que corrige ou pergunta.
    @Test
    void patchInvalidoVoltaAoAgenteComAsViolacoesESemRascunho() {
        AssistantToolbox t = base().build();
        JsonNode r = t.proposePatch(PatchValidatorTest.patch("[" + PatchValidatorTest.MEDIDOR.formatted(6, 0, "metas.diretoria") + "]"));
        assertThat(r.path("ok").asBoolean()).isFalse();
        assertThat(r.path("violations").get(0).path("code").asString()).isEqualTo(PatchCodes.DATASET);
        assertThat(t.drafts()).isEmpty();
        assertThat(eventos).noneMatch(e -> e instanceof AssistantEvent.Draft);
    }

    // Cenário: Chamadas de ferramenta demais.
    @Test
    void decimaTerceiraChamadaPassaDoOrcamentoEORascunhoAnteriorFica() {
        AssistantToolbox t = base().build();
        t.proposePatch(PatchValidatorTest.patch("[" + PatchValidatorTest.MEDIDOR.formatted(6, 0, "metas.supervisor") + "]"));
        for (int i = 0; i < 11; i++) {
            t.listWidgetTypes();
        }
        assertThatThrownBy(t::listDatasets).isInstanceOfSatisfying(AssistantBudgetExceededException.class,
                e -> assertThat(e.setting()).isEqualTo("assistant.max-tool-calls"));
        assertThat(t.drafts()).hasSize(1);
    }

    @Test
    void tokensAcimaDoOrcamento() {
        AssistantToolbox t = base().budget(new AssistantToolbox.Budget(1000, 12)).build();
        t.reportTokens(900);
        assertThatThrownBy(() -> t.reportTokens(1001)).isInstanceOfSatisfying(AssistantBudgetExceededException.class,
                e -> assertThat(e.setting()).isEqualTo("assistant.max-tokens-per-message"));
    }

    // Cenário: Opção desligada — nenhuma linha de dataset sai sem o tenant ligar o envio de amostras.
    @Test
    void semAmostrasNenhumaLinhaDeDadosEComAmostrasNoMaximoOLimite() {
        AssistantToolbox sem = base().build();
        JsonNode lista = sem.listDatasets();
        assertThat(lista).hasSize(2);
        assertThat(lista.get(0).has("sample")).isFalse();
        assertThat(lista.get(0).path("output").get(0).path("unit").asString()).isEqualTo("BRL");
        assertThat(JSON.writeValueAsString(sem.getDashboardContext())).doesNotContain("\"rows\"");

        Map<String, Integer> pedidas = new HashMap<>();
        AssistantToolbox com = base().samples((key, max) -> {
            pedidas.put(key, max);
            List<Map<String, Object>> rows = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                rows.add(Map.of("realizado", i, "meta", 10));
            }
            return rows;
        }, 3).build();
        assertThat(com.listDatasets().get(0).path("sample")).hasSize(3);
        assertThat(pedidas).containsEntry("metas.supervisor", 3);
    }

    @Test
    void contextoTrazSelecaoModoERascunhoEmDiscussao() {
        JsonNode ctx = base().currentDraft(JSON.readTree("{\"summary\": \"antes\", \"ops\": []}")).build().getDashboardContext();
        assertThat(ctx.path("selection").get(0).asString()).isEqualTo("w1");
        assertThat(ctx.path("layoutMode").asString()).isEqualTo("grid");
        assertThat(ctx.path("draft").path("summary").asString()).isEqualTo("antes");
        assertThat(ctx.path("dashboard").path("widgets")).hasSize(1);
    }

    @Test
    void chamadaPeloNomeComArgumentoFaltandoOuFerramentaDesconhecida() {
        AssistantToolbox t = base().build();
        assertThat(t.call("renderDraft", JSON.createObjectNode()).path("error").asString()).isEqualTo("missing-argument");
        assertThat(t.call("aplicarPatch", null).path("error").asString()).isEqualTo("unknown-tool");
        assertThat(t.call("listWidgetTypes", null)).hasSize(3);
        assertThat(t.toolCalls()).isEqualTo(3);
    }

    @Test
    void definicoesDasFerramentasBatemComAInterface() {
        assertThat(AssistantToolSpecs.definitions().valueStream().map(d -> d.path("name").asString())).containsExactly(
                AssistantTools.LIST_WIDGET_TYPES, AssistantTools.LIST_DATASETS, AssistantTools.GET_DASHBOARD_CONTEXT,
                AssistantTools.PROPOSE_PATCH, AssistantTools.RENDER_DRAFT, AssistantTools.ASK_USER);
        assertThat(AssistantToolSpecs.definitions().get(3).path("parameters").path("properties").path("ops").path("items")
                .path("properties").path("op").path("enum").valueStream().map(JsonNode::asString))
                .containsExactlyInAnyOrderElementsOf(PatchApplier.OPERATIONS);
    }
}
