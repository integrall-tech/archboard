package tech.integrall.archboard.core.assistente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.painel.Violation;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Aplicador puro de patch (add-design-assistant, 1.3; RFC-004, seção 2.2). */
class PatchApplierTest {

    static final JsonMapper JSON = JsonMapper.builder().build();

    static ObjectNode painel() {
        return (ObjectNode) JSON.readTree("""
                {"schemaVersion": 1, "name": "Vendas", "layout": {"mode": "grid", "columns": 24, "rowHeight": 16, "gap": 8},
                 "variables": [{"key": "filial", "type": "string"}],
                 "filters": [{"id": "f1", "variable": "filial", "targets": ["w1", "a1"]}],
                 "widgets": [
                   {"id": "w1", "type": "kpi-card", "typeVersion": 1, "placement": {"lg": {"x": 0, "y": 0, "w": 6, "h": 6}},
                    "props": {"title": "Faturamento"}, "data": {"dataset": "vendas.total", "mapping": {"value": "total"}}},
                   {"id": "abas", "type": "tabs", "typeVersion": 1, "placement": {"lg": {"x": 6, "y": 0, "w": 12, "h": 10}}},
                   {"id": "a1", "type": "kpi-card", "typeVersion": 1, "parent": {"id": "abas", "slot": "t1"},
                    "placement": {"lg": {"x": 0, "y": 0, "w": 6, "h": 4}}}
                 ]}""");
    }

    static JsonNode patch(String ops) {
        return JSON.readTree("{\"summary\": \"teste\", \"ops\": " + ops + "}");
    }

    @Test
    void widgetNovoRecebeIdProvisorioEOPainelOriginalNaoMuda() {
        ObjectNode antes = painel();
        PatchApplier.Result r = PatchApplier.apply(antes, patch("""
                [{"op": "addWidget", "widget": {"type": "gauge", "typeVersion": 1, "placement": {"lg": {"x": 0, "y": 10, "w": 6, "h": 6}}}},
                 {"op": "addWidget", "widget": {"id": "novo-7", "type": "line", "typeVersion": 1, "placement": {"lg": {"x": 6, "y": 10, "w": 6, "h": 6}}}},
                 {"op": "addWidget", "widget": {"type": "bar", "typeVersion": 1, "placement": {"lg": {"x": 12, "y": 10, "w": 6, "h": 6}}}}]"""));
        assertThat(r.violations()).isEmpty();
        assertThat(r.dashboard().path("widgets").valueStream().map(w -> w.path("id").asString()))
                .containsExactly("w1", "abas", "a1", "novo-1", "novo-7", "novo-2");
        assertThat(r.touched()).containsEntry("novo-1", 0).containsEntry("novo-7", 1).containsEntry("novo-2", 2);
        assertThat(antes).isEqualTo(painel());
    }

    @Test
    void idDefinitivoNoWidgetNovoERecusado() {
        PatchApplier.Result r = PatchApplier.apply(painel(), patch("""
                [{"op": "addWidget", "widget": {"id": "w9", "type": "gauge", "typeVersion": 1, "placement": {"lg": {"x": 0, "y": 10, "w": 6, "h": 6}}}}]"""));
        assertThat(r.violations()).extracting(Violation::path, Violation::code)
                .containsExactly(tuple("$.ops[0].widget.id", PatchCodes.SCHEMA));
    }

    @Test
    void updateWidgetGravaCaminhosAninhadosERemoveComNulo() {
        PatchApplier.Result r = PatchApplier.apply(painel(), patch("""
                [{"op": "updateWidget", "id": "w1", "set": {"data.params.filial": "{{filial}}", "props.title": null,
                  "style.background": "#fff"}}]"""));
        assertThat(r.violations()).isEmpty();
        JsonNode w1 = r.dashboard().path("widgets").get(0);
        assertThat(w1.path("data").path("params").path("filial").asString()).isEqualTo("{{filial}}");
        assertThat(w1.path("data").path("dataset").asString()).isEqualTo("vendas.total");
        assertThat(w1.path("props").has("title")).isFalse();
        assertThat(w1.path("style").path("background").asString()).isEqualTo("#fff");
        assertThat(r.touched()).containsOnlyKeys("w1");
    }

    // Cenário: Caminho fora da lista.
    @Test
    void caminhoForaDaListaBrancaERecusado() {
        PatchApplier.Result r = PatchApplier.apply(painel(), patch("""
                [{"op": "updateWidget", "id": "a1", "set": {"parent.id": "w1", "type": "gauge", "props": {}, "props.__proto__.x": 1,
                  "props..x": 1}}]"""));
        assertThat(r.violations()).extracting(Violation::code).containsOnly(PatchCodes.PATH_NOT_ALLOWED);
        assertThat(r.violations()).extracting(Violation::path).containsExactlyInAnyOrder(
                "$.ops[0].set.parent.id", "$.ops[0].set.type", "$.ops[0].set.props", "$.ops[0].set.props.__proto__.x",
                "$.ops[0].set.props..x");
        // Nada foi aplicado.
        assertThat(r.dashboard()).isEqualTo(painel());
    }

    @Test
    void operacaoSobreWidgetNovoDoMesmoPatchEWidgetInexistente() {
        PatchApplier.Result r = PatchApplier.apply(painel(), patch("""
                [{"op": "addWidget", "widget": {"type": "gauge", "typeVersion": 1, "placement": {"lg": {"x": 0, "y": 10, "w": 6, "h": 6}}}},
                 {"op": "moveWidget", "id": "novo-1", "placement": {"lg": {"x": 18, "y": 0, "w": 6, "h": 6}}},
                 {"op": "updateWidget", "id": "w99", "set": {"props.title": "x"}}]"""));
        assertThat(r.violations()).extracting(Violation::path, Violation::code)
                .containsExactly(tuple("$.ops[2].id", PatchCodes.WIDGET_NOT_FOUND));
        assertThat(r.dashboard().path("widgets").get(3).path("placement").path("lg").path("x").asInt()).isEqualTo(18);
        assertThat(r.touched()).containsEntry("novo-1", 1);
    }

    @Test
    void removerLevaOsFilhosEAsReferenciasDosFiltros() {
        PatchApplier.Result r = PatchApplier.apply(painel(), patch("[{\"op\": \"removeWidget\", \"id\": \"abas\"}]"));
        assertThat(r.violations()).isEmpty();
        assertThat(r.dashboard().path("widgets").valueStream().map(w -> w.path("id").asString())).containsExactly("w1");
        assertThat(r.dashboard().path("filters").get(0).path("targets").valueStream().map(JsonNode::asString)).containsExactly("w1");
    }

    // setBlueprint fica fora desta versão (spec design-assistant, "Patch restrito ao que o agente pode mudar").
    @Test
    void setBlueprintEOperacaoDesconhecidaSaoRecusadas() {
        PatchApplier.Result r = PatchApplier.apply(painel(), patch("""
                [{"op": "setBlueprint", "blueprint": {"nodes": [], "edges": []}}, {"op": "aplicar"}, 3]"""));
        assertThat(r.violations()).extracting(Violation::path, Violation::code).containsExactly(
                tuple("$.ops[0].op", PatchCodes.SCHEMA), tuple("$.ops[1].op", PatchCodes.SCHEMA), tuple("$.ops[2].op", PatchCodes.SCHEMA));
    }

    @Test
    void variavelFiltroTemaELayout() {
        PatchApplier.Result r = PatchApplier.apply(painel(), patch("""
                [{"op": "addVariable", "variable": {"key": "vendedor", "type": "string"}},
                 {"op": "addFilter", "filter": {"id": "f2", "variable": "vendedor", "targets": []}},
                 {"op": "setTheme", "theme": {"scheme": "dark"}},
                 {"op": "setLayout", "layout": {"rowHeight": 20}}]"""));
        assertThat(r.violations()).isEmpty();
        assertThat(r.dashboard().path("variables").size()).isEqualTo(2);
        assertThat(r.dashboard().path("filters").size()).isEqualTo(2);
        assertThat(r.dashboard().path("theme").path("scheme").asString()).isEqualTo("dark");
        assertThat(r.dashboard().path("layout").path("rowHeight").asInt()).isEqualTo(20);
        assertThat(r.dashboard().path("layout").path("columns").asInt()).isEqualTo(24);
    }

    @Test
    void patchSemResumoOuSemOperacoes() {
        PatchApplier.Result r = PatchApplier.apply(painel(), JSON.readTree("{\"ops\": []}"));
        assertThat(r.violations()).extracting(Violation::path).containsExactly("$.summary", "$.ops");
    }
}
