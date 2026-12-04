package tech.integrall.archboard.assistant;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import tech.integrall.archboard.core.assistente.AssistantBudgetExceededException;
import tech.integrall.archboard.core.assistente.AssistantEvent;
import tech.integrall.archboard.core.assistente.AssistantRequest;
import tech.integrall.archboard.core.assistente.AssistantToolbox;
import tech.integrall.archboard.core.assistente.AssistantTools;
import tech.integrall.archboard.core.assistente.PatchApplier;
import tech.integrall.archboard.core.assistente.PatchValidator;
import tech.integrall.archboard.core.assistente.WidgetTypeCatalog;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinition;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinitions;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Pedidos de referência (add-design-assistant, 5.1): roda cada caso pelo laço real ({@link DefaultDesignAssistant})
 * com as ferramentas e a validação reais, e confere o resultado. O provedor é o modelo simulado (CI, com o roteiro
 * do caso) ou o de verdade (avaliação local).
 */
final class AvaliacaoDePedidos {

    static final JsonMapper JSON = JsonMapper.builder().build();
    static final JsonNode REFERENCIA = carregar();

    record Caso(String nome, String pedido, JsonNode esperado, JsonNode roteiro) {
        @Override
        public String toString() {
            return nome;
        }
    }

    /** O resultado de um caso: o que falhou (vazio quando passou), e o consumo. */
    record Resultado(Caso caso, List<String> falhas, int tokens, int chamadas, String texto) {
        boolean passou() {
            return falhas.isEmpty();
        }
    }

    private AvaliacaoDePedidos() {
    }

    static List<Caso> casos() {
        List<Caso> out = new ArrayList<>();
        for (JsonNode c : REFERENCIA.path("casos")) {
            out.add(new Caso(c.path("nome").asString(), c.path("pedido").asString(), c.path("esperado"), c.path("roteiro")));
        }
        return out;
    }

    /** Roda o caso com o provedor e o modelo dados, com o orçamento padrão do tenant (RFC-005). */
    static Resultado avaliar(Caso caso, ModelProvider provedor, String modelo) {
        List<AssistantEvent> eventos = new ArrayList<>();
        AssistantToolbox ferramentas = AssistantToolbox.builder()
                .widgetTypes(WidgetTypeCatalog.parse(REFERENCIA.path("catalogo"), List.of("*")))
                .datasets(datasets())
                .dashboard((ObjectNode) REFERENCIA.path("painel").deepCopy())
                .validator(new PatchValidator(new DashboardFormat()))
                .budget(new AssistantToolbox.Budget(20_000, 12))
                .events(eventos::add)
                .build();
        Gravador gravador = new Gravador(ferramentas);
        List<String> falhas = new ArrayList<>();
        try {
            new DefaultDesignAssistant(provedor).respond(new AssistantRequest("ref", "pt-BR", modelo, List.of(), caso.pedido(), () -> false),
                    gravador, eventos::add);
        } catch (AssistantBudgetExceededException e) {
            falhas.add("orçamento estourado: " + e.setting());
        }
        StringBuilder texto = new StringBuilder();
        eventos.stream().filter(e -> e instanceof AssistantEvent.Text).forEach(e -> texto.append(((AssistantEvent.Text) e).delta()));
        conferir(caso.esperado(), ferramentas, eventos, gravador, falhas);
        return new Resultado(caso, falhas, ferramentas.tokens(), ferramentas.toolCalls(), texto.toString());
    }

    private static void conferir(JsonNode esperado, AssistantToolbox ferramentas, List<AssistantEvent> eventos, Gravador gravador,
                                 List<String> falhas) {
        boolean mostrou = eventos.stream().anyMatch(e -> e instanceof AssistantEvent.Draft);
        if (esperado.path("pergunta").asBoolean(false)) {
            if (eventos.stream().noneMatch(e -> e instanceof AssistantEvent.Question)) {
                falhas.add("esperava uma pergunta ao autor");
            }
            if (mostrou) {
                falhas.add("não esperava rascunho antes da resposta do autor");
            }
            return;
        }
        if (!mostrou || ferramentas.drafts().isEmpty()) {
            falhas.add("nenhum rascunho mostrado ao autor");
            return;
        }
        // O último rascunho mostrado é o que o autor decide.
        AssistantToolbox.Draft ultimo = ferramentas.drafts().get(ferramentas.drafts().size() - 1);
        PatchApplier.Result aplicado = PatchApplier.apply(REFERENCIA.path("painel"), ultimo.patch());
        List<JsonNode> novos = new ArrayList<>();
        for (JsonNode w : aplicado.dashboard().path("widgets")) {
            if (PatchApplier.PROVISIONAL_ID.matcher(w.path("id").asString("")).matches()) {
                novos.add(w);
            }
        }
        for (JsonNode cria : esperado.path("cria")) {
            String tipo = cria.path("type").asString();
            JsonNode ds = cria.get("dataset");
            boolean achou = novos.stream().anyMatch(w -> w.path("type").asString().equals(tipo)
                    && (ds == null || ds.isNull() ? !w.path("data").has("dataset")
                        : ds.asString().equals(w.path("data").path("dataset").asString(null))));
            if (!achou) {
                falhas.add("esperava widget novo " + tipo + " com dataset " + (ds == null || ds.isNull() ? "nenhum" : ds.asString())
                        + "; veio " + novos.stream().map(w -> w.path("type").asString() + "/" + w.path("data").path("dataset").asString("-")).toList());
            }
        }
        for (JsonNode altera : esperado.path("altera")) {
            String id = altera.path("id").asString();
            JsonNode w = null;
            for (JsonNode x : aplicado.dashboard().path("widgets")) {
                if (id.equals(x.path("id").asString())) {
                    w = x;
                }
            }
            for (var e : altera.properties()) {
                if (e.getKey().equals("id")) {
                    continue;
                }
                JsonNode atual = w;
                for (String parte : e.getKey().split("\\.")) {
                    atual = atual == null ? null : atual.get(parte);
                }
                if (atual == null || !atual.equals(e.getValue())) {
                    falhas.add("esperava " + id + "." + e.getKey() + " = " + e.getValue() + "; veio " + atual);
                }
            }
        }
        if (esperado.has("recusaAntes")) {
            String codigo = esperado.path("recusaAntes").asString();
            boolean recusado = gravador.resultados.stream().anyMatch(r -> !r.path("ok").asBoolean(true)
                    && r.path("violations").valueStream().anyMatch(v -> codigo.equals(v.path("code").asString())));
            if (!recusado) {
                falhas.add("esperava a recusa " + codigo + " devolvida ao agente antes do rascunho");
            }
        }
    }

    static List<DatasetDefinition> datasets() {
        List<DatasetDefinition> out = new ArrayList<>();
        for (JsonNode d : REFERENCIA.path("datasets")) {
            out.add(DatasetDefinitions.parse(d, false, null));
        }
        return out;
    }

    /** O modelo simulado com o roteiro do caso; {@code $ultimo} é o draftId do último patch aceito. */
    static ModelProvider simulado(Caso caso) {
        AtomicInteger turno = new AtomicInteger();
        AtomicInteger ids = new AtomicInteger();
        return (request, text, cancelled) -> {
            JsonNode passo = caso.roteiro().get(turno.getAndIncrement());
            if (passo == null) {
                return new ModelProvider.Turn("", List.of(), 10, "stop");
            }
            String ultimoRascunho = null;
            for (ModelProvider.Message m : request.messages()) {
                if (m.role().equals("tool") && m.content() != null) {
                    JsonNode r = JSON.readTree(m.content());
                    if (r.path("draftId").isString()) {
                        ultimoRascunho = r.path("draftId").asString();
                    }
                }
            }
            String t = passo.path("texto").asString("");
            if (!t.isEmpty()) {
                text.accept(t);
            }
            List<ModelProvider.ToolCall> chamadas = new ArrayList<>();
            for (JsonNode c : passo.path("chamadas")) {
                ObjectNode args = c.has("arguments") ? (ObjectNode) c.get("arguments").deepCopy() : JSON.createObjectNode();
                if ("$ultimo".equals(c.path("draftId").asString(null))) {
                    args.put("draftId", ultimoRascunho);
                }
                chamadas.add(new ModelProvider.ToolCall("c" + ids.incrementAndGet(), c.path("name").asString(), JSON.writeValueAsString(args)));
            }
            return new ModelProvider.Turn(t, chamadas, 400, chamadas.isEmpty() ? "stop" : "tool_calls");
        };
    }

    /** Ferramentas que guardam os resultados devolvidos ao agente (para conferir a recusa que volta a ele). */
    static final class Gravador implements AssistantTools {
        final AssistantTools ferramentas;
        final List<JsonNode> resultados = new ArrayList<>();

        Gravador(AssistantTools ferramentas) {
            this.ferramentas = ferramentas;
        }

        private JsonNode g(JsonNode r) {
            resultados.add(r);
            return r;
        }

        @Override public JsonNode listWidgetTypes() { return g(ferramentas.listWidgetTypes()); }
        @Override public JsonNode listDatasets() { return g(ferramentas.listDatasets()); }
        @Override public JsonNode getDashboardContext() { return g(ferramentas.getDashboardContext()); }
        @Override public JsonNode proposePatch(JsonNode patch) { return g(ferramentas.proposePatch(patch)); }
        @Override public JsonNode renderDraft(String draftId) { return g(ferramentas.renderDraft(draftId)); }
        @Override public JsonNode askUser(String question) { return g(ferramentas.askUser(question)); }
        @Override public void reportTokens(int totalTokens) { ferramentas.reportTokens(totalTokens); }
        @Override public JsonNode call(String name, JsonNode arguments) { return g(ferramentas.call(name, arguments)); }
    }

    private static JsonNode carregar() {
        try (InputStream in = AvaliacaoDePedidos.class.getResourceAsStream("pedidos-de-referencia.json")) {
            return JSON.readTree(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
