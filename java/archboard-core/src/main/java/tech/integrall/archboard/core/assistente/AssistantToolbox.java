package tech.integrall.archboard.core.assistente;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinition;
import tech.integrall.archboard.core.dados.definicao.OutputField;
import tech.integrall.archboard.core.dados.definicao.ParamSpec;
import tech.integrall.archboard.core.painel.Violation;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * As ferramentas do agente presas a uma mensagem (ADR-009). Conta as chamadas contra
 * {@code assistant.max-tool-calls} e os tokens contra {@code assistant.max-tokens-per-message}, emite os eventos
 * {@code tool}, {@code draft} e {@code question} e guarda os rascunhos aceitos pela validação.
 *
 * <p>Não lê linhas de dados por conta própria: as amostras, quando o tenant liga o envio, chegam prontas por
 * {@link SampleSource}, já com o escopo do usuário (spec design-assistant, "Agente restrito a metadados").
 */
public final class AssistantToolbox implements AssistantTools {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** Amostras de linhas de um dataset, já lidas com o escopo do usuário. */
    @FunctionalInterface
    public interface SampleSource {
        List<Map<String, Object>> rows(String datasetKey, int max);
    }

    /** Orçamento de uma mensagem. */
    public record Budget(int maxTokens, int maxToolCalls) {
    }

    /** Rascunho aceito pela validação: o patch como o agente mandou e o painel resultante. */
    public record Draft(String draftId, String summary, JsonNode patch, ObjectNode dashboard) {
    }

    private final WidgetTypeCatalog widgetTypes;
    private final ArrayNode datasets;
    private final Set<String> visibleDatasets;
    private final ObjectNode dashboard;
    private final List<String> selection;
    private final JsonNode currentDraft;
    private final PatchValidator validator;
    private final Budget budget;
    private final AssistantEventSink events;
    private final Supplier<String> draftIds;
    private final Map<String, Draft> drafts = new LinkedHashMap<>();
    private int toolCalls;
    private int tokens;

    private AssistantToolbox(Builder b) {
        this.widgetTypes = Objects.requireNonNull(b.widgetTypes, "widgetTypes");
        this.dashboard = Objects.requireNonNull(b.dashboard, "dashboard").deepCopy();
        this.validator = Objects.requireNonNull(b.validator, "validator");
        this.budget = Objects.requireNonNull(b.budget, "budget");
        this.events = Objects.requireNonNull(b.events, "events");
        this.selection = List.copyOf(b.selection);
        this.currentDraft = b.currentDraft == null ? null : b.currentDraft.deepCopy();
        this.draftIds = b.draftIds;
        this.visibleDatasets = b.datasets.stream().map(DatasetDefinition::key).collect(java.util.stream.Collectors.toUnmodifiableSet());
        this.datasets = datasetsJson(b.datasets, b.samples, b.maxSampleRows);
    }

    public static Builder builder() {
        return new Builder();
    }

    // --------------------------------------------------------------------------------------------- ferramentas

    @Override
    public JsonNode listWidgetTypes() {
        return counted(LIST_WIDGET_TYPES, widgetTypes::toJson);
    }

    @Override
    public JsonNode listDatasets() {
        return counted(LIST_DATASETS, datasets::deepCopy);
    }

    @Override
    public JsonNode getDashboardContext() {
        return counted(GET_DASHBOARD_CONTEXT, () -> {
            ObjectNode out = JSON.createObjectNode();
            out.set("dashboard", dashboard.deepCopy());
            ArrayNode sel = out.putArray("selection");
            selection.forEach(sel::add);
            out.put("layoutMode", dashboard.path("layout").path("mode").asString(""));
            if (currentDraft != null) {
                out.set("draft", currentDraft.deepCopy());
            }
            return out;
        });
    }

    @Override
    public JsonNode proposePatch(JsonNode patch) {
        return counted(PROPOSE_PATCH, () -> {
            PatchValidator.Result r = validator.validate(dashboard, patch,
                    new PatchValidator.Context(widgetTypes, visibleDatasets));
            ObjectNode out = JSON.createObjectNode();
            if (!r.valid()) {
                out.put("ok", false);
                ArrayNode list = out.putArray("violations");
                for (Violation v : r.violations()) {
                    ObjectNode o = list.addObject();
                    o.put("path", v.path());
                    o.put("code", v.code());
                    o.set("params", JSON.valueToTree(v.params()));
                }
                return out;
            }
            String id = draftIds.get();
            String summary = patch.path("summary").asString("");
            drafts.put(id, new Draft(id, summary, patch.deepCopy(), r.dashboard()));
            out.put("ok", true);
            out.put("draftId", id);
            out.put("summary", summary);
            return out;
        });
    }

    @Override
    public JsonNode renderDraft(String draftId) {
        return counted(RENDER_DRAFT, () -> {
            Draft d = drafts.get(draftId);
            if (d == null) {
                return error("draft-not-found");
            }
            events.emit(new AssistantEvent.Draft(d.draftId(), d.summary(), d.patch().deepCopy()));
            return JSON.createObjectNode().put("ok", true);
        });
    }

    @Override
    public JsonNode askUser(String question) {
        return counted(ASK_USER, () -> {
            events.emit(new AssistantEvent.Question(question));
            return JSON.createObjectNode().put("ok", true).put("note", "a resposta do autor chega na próxima mensagem");
        });
    }

    @Override
    public void reportTokens(int totalTokens) {
        tokens = Math.max(tokens, totalTokens);
        if (tokens > budget.maxTokens()) {
            throw new AssistantBudgetExceededException(SettingsCatalog.ASSISTANT_MAX_TOKENS_PER_MESSAGE.key());
        }
    }

    @Override
    public JsonNode call(String name, JsonNode arguments) {
        JsonNode args = arguments == null || arguments.isNull() ? JSON.createObjectNode() : arguments;
        return switch (name == null ? "" : name) {
            case LIST_WIDGET_TYPES -> listWidgetTypes();
            case LIST_DATASETS -> listDatasets();
            case GET_DASHBOARD_CONTEXT -> getDashboardContext();
            case PROPOSE_PATCH -> proposePatch(args);
            case RENDER_DRAFT -> args.path("draftId").isString() ? renderDraft(args.get("draftId").asString())
                    : counted(RENDER_DRAFT, () -> missing("draftId"));
            case ASK_USER -> args.path("question").isString() ? askUser(args.get("question").asString())
                    : counted(ASK_USER, () -> missing("question"));
            default -> counted(String.valueOf(name), () -> error("unknown-tool"));
        };
    }

    // --------------------------------------------------------------------------------------------- estado

    /** Chamadas de ferramenta feitas na mensagem. */
    public int toolCalls() {
        return toolCalls;
    }

    /** Tokens informados na mensagem. */
    public int tokens() {
        return tokens;
    }

    /** Rascunhos aceitos pela validação, na ordem em que foram propostos. */
    public List<Draft> drafts() {
        return List.copyOf(drafts.values());
    }

    // ---------------------------------------------------------------------------------------------

    private JsonNode counted(String name, Supplier<JsonNode> body) {
        if (++toolCalls > budget.maxToolCalls()) {
            throw new AssistantBudgetExceededException(SettingsCatalog.ASSISTANT_MAX_TOOL_CALLS.key());
        }
        events.emit(new AssistantEvent.Tool(name, AssistantEvent.Tool.STARTED));
        JsonNode result = body.get();
        boolean ok = !result.has("ok") || result.path("ok").asBoolean();
        events.emit(new AssistantEvent.Tool(name, ok ? AssistantEvent.Tool.FINISHED : AssistantEvent.Tool.FAILED));
        return result;
    }

    private static ObjectNode error(String code) {
        return JSON.createObjectNode().put("ok", false).put("error", code);
    }

    private static ObjectNode missing(String argument) {
        return error("missing-argument").put("argument", argument);
    }

    /** Datasets como o agente os vê: metadados e, só com amostras ligadas, algumas linhas. */
    static ArrayNode datasetsJson(Collection<DatasetDefinition> definitions, SampleSource samples, int maxSampleRows) {
        ArrayNode out = JSON.createArrayNode();
        for (DatasetDefinition d : definitions) {
            ObjectNode o = out.addObject();
            o.put("key", d.key());
            o.put("name", d.name());
            o.put("type", d.type().value());
            ArrayNode params = o.putArray("params");
            for (ParamSpec p : d.params()) {
                ObjectNode param = params.addObject().put("name", p.name()).put("type", p.type().value())
                        .put("required", p.required());
                if (!p.options().isEmpty()) {
                    ArrayNode options = param.putArray("options");
                    p.options().forEach(opcao -> options.add(opcao.value()));
                }
            }
            ArrayNode output = o.putArray("output");
            for (OutputField f : d.output()) {
                ObjectNode field = output.addObject().put("field", f.field());
                if (f.type() != null) {
                    field.put("type", f.type());
                }
                if (f.role() != null) {
                    field.put("role", f.role());
                }
                if (f.unit() != null) {
                    field.put("unit", f.unit());
                }
            }
            if (samples != null && maxSampleRows > 0) {
                List<Map<String, Object>> rows = samples.rows(d.key(), maxSampleRows);
                o.set("sample", JSON.valueToTree(rows.subList(0, Math.min(rows.size(), maxSampleRows))));
            }
        }
        return out;
    }

    /** Monta as ferramentas de uma mensagem. */
    public static final class Builder {
        private WidgetTypeCatalog widgetTypes;
        private Collection<DatasetDefinition> datasets = List.of();
        private SampleSource samples;
        private int maxSampleRows;
        private ObjectNode dashboard;
        private List<String> selection = List.of();
        private JsonNode currentDraft;
        private PatchValidator validator;
        private Budget budget;
        private AssistantEventSink events;
        private Supplier<String> draftIds = () -> UUID.randomUUID().toString();

        public Builder widgetTypes(WidgetTypeCatalog v) { this.widgetTypes = v; return this; }

        /** Datasets visíveis ao usuário. */
        public Builder datasets(Collection<DatasetDefinition> v) { this.datasets = List.copyOf(v); return this; }

        /** Amostras, só quando {@code assistant.send-data-samples} está ligado; sem chamar, nenhuma linha vai ao modelo. */
        public Builder samples(SampleSource v, int maxRows) { this.samples = v; this.maxSampleRows = maxRows; return this; }

        public Builder dashboard(ObjectNode v) { this.dashboard = v; return this; }

        public Builder selection(List<String> v) { this.selection = v == null ? List.of() : v; return this; }

        /** O patch do rascunho em discussão ("ajustar"). */
        public Builder currentDraft(JsonNode v) { this.currentDraft = v; return this; }

        public Builder validator(PatchValidator v) { this.validator = v; return this; }

        public Builder budget(Budget v) { this.budget = v; return this; }

        public Builder events(AssistantEventSink v) { this.events = v; return this; }

        public Builder draftIds(Supplier<String> v) { this.draftIds = v; return this; }

        public AssistantToolbox build() {
            return new AssistantToolbox(this);
        }
    }
}
