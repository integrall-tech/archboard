package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.assistente.AssistantBudgetExceededException;
import tech.integrall.archboard.core.assistente.AssistantEvent;
import tech.integrall.archboard.core.assistente.AssistantRequest;
import tech.integrall.archboard.core.assistente.AssistantToolbox;
import tech.integrall.archboard.core.assistente.AssistantTools;
import tech.integrall.archboard.core.assistente.DesignAssistant;
import tech.integrall.archboard.core.assistente.PatchValidator;
import tech.integrall.archboard.core.assistente.WidgetTypeCatalog;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinitions;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Suíte de contrato do {@link DesignAssistant} (ADR-009; ADR-026, item 7). Toda implementação, a padrão e a do
 * hospedeiro sobre o próprio runtime de agentes, estende esta classe e liga o runtime ao {@link SimulatedModel}: no
 * lugar do modelo de verdade, cada turno vem do roteiro do teste, e os resultados das ferramentas voltam a ele.
 */
public abstract class DesignAssistantContract {

    protected static final JsonMapper JSON = JsonMapper.builder().build();

    /** Uma chamada de ferramenta do modelo simulado. */
    public record SimulatedCall(String name, JsonNode arguments) {
        public SimulatedCall {
            Objects.requireNonNull(name, "name");
            arguments = arguments == null ? JSON.createObjectNode() : arguments;
        }
    }

    /** Um turno do modelo simulado: texto, chamadas de ferramenta e tokens usados no turno. */
    public record SimulatedTurn(String text, List<SimulatedCall> calls, int tokens) {
        public SimulatedTurn {
            text = text == null ? "" : text;
            calls = calls == null ? List.of() : List.copyOf(calls);
        }

        public static SimulatedTurn text(String text) {
            return new SimulatedTurn(text, List.of(), 10);
        }

        public static SimulatedTurn call(String name, JsonNode arguments) {
            return new SimulatedTurn("", List.of(new SimulatedCall(name, arguments)), 10);
        }
    }

    /**
     * O modelo do roteiro. O runtime chama {@link #next} a cada turno, com os resultados das ferramentas pedidas no
     * turno anterior, na mesma ordem (vazio no primeiro turno).
     */
    public static final class SimulatedModel {
        private final List<Function<List<JsonNode>, SimulatedTurn>> steps;
        private final List<List<JsonNode>> received = new ArrayList<>();

        @SafeVarargs
        public SimulatedModel(Function<List<JsonNode>, SimulatedTurn>... steps) {
            this.steps = List.of(steps);
        }

        public synchronized SimulatedTurn next(List<JsonNode> toolResults) {
            received.add(List.copyOf(toolResults));
            int i = received.size() - 1;
            if (i >= steps.size()) {
                throw new AssertionError("o roteiro tem " + steps.size() + " turnos; o runtime pediu mais um");
            }
            return steps.get(i).apply(toolResults);
        }

        /** Turnos pedidos pelo runtime. */
        public synchronized int turns() {
            return received.size();
        }
    }

    /** A implementação sob teste, com o runtime ligado ao modelo simulado. */
    protected abstract DesignAssistant assistantWith(SimulatedModel model);

    // --------------------------------------------------------------------------------------------- apoio

    private final List<AssistantEvent> events = new ArrayList<>();

    private static final String VALID_PATCH = """
            {"summary": "Medidor", "ops": [{"op": "addWidget", "widget": {"type": "gauge", "typeVersion": 1,
              "placement": {"lg": {"x": 6, "y": 0, "w": 6, "h": 6}}, "data": {"dataset": "metas.supervisor"}}}]}""";

    private AssistantToolbox toolbox(int maxTokens, int maxToolCalls) {
        return AssistantToolbox.builder()
                .widgetTypes(WidgetTypeCatalog.parse(JSON.readTree("""
                        [{"type": "kpi-card", "typeVersion": 1, "category": "indicator", "aiDescription": "Um número."},
                         {"type": "gauge", "typeVersion": 1, "category": "indicator", "aiDescription": "Meta."}]"""), List.of("*")))
                .datasets(List.of(DatasetDefinitions.parse(JSON.readTree("""
                        {"key": "metas.supervisor", "name": "Metas", "type": "static", "scope": {"tenant": "required"},
                         "output": [{"field": "realizado", "type": "number", "role": "measure"}],
                         "definition": {"rows": [{"realizado": 1}]}}"""), false, null)))
                .dashboard((ObjectNode) JSON.readTree("""
                        {"schemaVersion": 1, "name": "P", "layout": {"mode": "grid", "columns": 24, "rowHeight": 16, "gap": 8,
                         "breakpoints": {}}, "widgets": [{"id": "w1", "type": "kpi-card", "typeVersion": 1,
                         "placement": {"lg": {"x": 0, "y": 0, "w": 6, "h": 6}}}]}"""))
                .validator(new PatchValidator(new DashboardFormat()))
                .budget(new AssistantToolbox.Budget(maxTokens, maxToolCalls))
                .events(events::add)
                .build();
    }

    private static AssistantRequest request(java.util.function.BooleanSupplier cancelled) {
        return new AssistantRequest("s1", "pt-BR", "modelo-simulado",
                List.of(new AssistantRequest.Turn(AssistantRequest.Turn.USER, "antes")), "Adicione um medidor", cancelled);
    }

    private String text() {
        StringBuilder s = new StringBuilder();
        events.stream().filter(e -> e instanceof AssistantEvent.Text).forEach(e -> s.append(((AssistantEvent.Text) e).delta()));
        return s.toString();
    }

    // --------------------------------------------------------------------------------------------- contrato

    @Test
    void textoDoModeloSaiComoEventoText() {
        SimulatedModel model = new SimulatedModel(r -> SimulatedTurn.text("Olá, autor."));
        assistantWith(model).respond(request(() -> false), toolbox(20_000, 12), events::add);
        assertThat(text()).isEqualTo("Olá, autor.");
        assertThat(model.turns()).isEqualTo(1);
        // Só o texto é da implementação: done e error são do núcleo.
        assertThat(events).noneMatch(e -> e instanceof AssistantEvent.Done || e instanceof AssistantEvent.Error);
    }

    @Test
    void patchValidoPassaPelasFerramentasEViraRascunho() {
        SimulatedModel model = new SimulatedModel(
                r -> SimulatedTurn.call(AssistantTools.PROPOSE_PATCH, JSON.readTree(VALID_PATCH)),
                r -> SimulatedTurn.call(AssistantTools.RENDER_DRAFT, JSON.createObjectNode().put("draftId", r.get(0).path("draftId").asString())),
                r -> SimulatedTurn.text("Proponho um medidor."));
        AssistantToolbox tools = toolbox(20_000, 12);
        assistantWith(model).respond(request(() -> false), tools, events::add);
        assertThat(tools.drafts()).hasSize(1);
        assertThat(events).filteredOn(e -> e instanceof AssistantEvent.Draft).hasSize(1);
        assertThat(text()).isEqualTo("Proponho um medidor.");
    }

    // Spec design-assistant, cenário "Dataset inexistente": o erro volta ao agente.
    @Test
    void patchInvalidoVoltaAoModeloComAsViolacoes() {
        List<JsonNode> seen = new ArrayList<>();
        SimulatedModel model = new SimulatedModel(
                r -> SimulatedTurn.call(AssistantTools.PROPOSE_PATCH, JSON.readTree(VALID_PATCH.replace("metas.supervisor", "metas.x"))),
                r -> {
                    seen.addAll(r);
                    return SimulatedTurn.text("Esse dataset não existe.");
                });
        assistantWith(model).respond(request(() -> false), toolbox(20_000, 12), events::add);
        assertThat(seen).singleElement().satisfies(result -> {
            assertThat(result.path("ok").asBoolean()).isFalse();
            assertThat(result.path("violations").get(0).path("code").asString()).isEqualTo("assistant.patch.dataset");
        });
    }

    @Test
    void depoisDePerguntarARespostaTermina() {
        SimulatedModel model = new SimulatedModel(
                r -> SimulatedTurn.call(AssistantTools.ASK_USER, JSON.createObjectNode().put("question", "Qual período?")),
                r -> SimulatedTurn.text("não devia chegar aqui"));
        assistantWith(model).respond(request(() -> false), toolbox(20_000, 12), events::add);
        assertThat(model.turns()).isEqualTo(1);
        assertThat(events).contains(new AssistantEvent.Question("Qual período?"));
    }

    // Spec design-assistant, cenário "Chamadas de ferramenta demais": a exceção de orçamento passa adiante.
    @Test
    void orcamentoDeChamadasPassaAdiante() {
        SimulatedModel model = new SimulatedModel(r -> new SimulatedTurn("", List.of(
                new SimulatedCall(AssistantTools.LIST_WIDGET_TYPES, null), new SimulatedCall(AssistantTools.LIST_DATASETS, null)), 10),
                r -> SimulatedTurn.text("fim"));
        assertThatThrownBy(() -> assistantWith(model).respond(request(() -> false), toolbox(20_000, 1), events::add))
                .isInstanceOf(AssistantBudgetExceededException.class);
    }

    @Test
    void tokensSaoInformadosEOOrcamentoDeTokensPassaAdiante() {
        SimulatedModel model = new SimulatedModel(r -> new SimulatedTurn("muito texto", List.of(), 30_000));
        assertThatThrownBy(() -> assistantWith(model).respond(request(() -> false), toolbox(20_000, 12), events::add))
                .isInstanceOfSatisfying(AssistantBudgetExceededException.class,
                        e -> assertThat(e.setting()).isEqualTo("assistant.max-tokens-per-message"));
    }

    @Test
    void designerFechadoParaAntesDasFerramentas() {
        AtomicBoolean closed = new AtomicBoolean();
        SimulatedModel model = new SimulatedModel(r -> {
            closed.set(true);
            return SimulatedTurn.call(AssistantTools.LIST_WIDGET_TYPES, null);
        }, r -> SimulatedTurn.text("não devia chegar aqui"));
        AssistantToolbox tools = toolbox(20_000, 12);
        assistantWith(model).respond(request(closed::get), tools, events::add);
        assertThat(model.turns()).isEqualTo(1);
        assertThat(tools.toolCalls()).isZero();
    }
}
