package tech.integrall.archboard.core.assistente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tech.integrall.archboard.core.painel.Violation;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Validação de patch pelo núcleo (add-design-assistant, 1.4; spec design-assistant, "Patch validado pelo núcleo"). */
class PatchValidatorTest {

    static final JsonMapper JSON = JsonMapper.builder().build();
    static final PatchValidator VALIDATOR = new PatchValidator(new DashboardFormat());

    static WidgetTypeCatalog catalogo() {
        return WidgetTypeCatalog.parse(JSON.readTree("""
                [{"type": "kpi-card", "typeVersion": 1, "category": "indicator", "aiDescription": "Um número com variação."},
                 {"type": "gauge", "typeVersion": 1, "category": "indicator", "aiDescription": "Atingimento de meta."},
                 {"type": "group", "typeVersion": 1, "category": "structure", "aiDescription": "Agrupa widgets."}]"""), List.of("*"));
    }

    static final PatchValidator.Context CTX = new PatchValidator.Context(catalogo(), Set.of("vendas.total", "metas.supervisor"));

    static ObjectNode painel(String mode) {
        String placement = mode.equals("grid") ? "{\"lg\": {\"x\": 0, \"y\": 0, \"w\": 6, \"h\": 6}}"
                : "{\"x\": 0, \"y\": 0, \"w\": 300, \"h\": 200}";
        return (ObjectNode) JSON.readTree("""
                {"schemaVersion": 1, "name": "Vendas", "layout": {"mode": "%s", "columns": 24, "rowHeight": 16, "gap": 8,
                  "breakpoints": {}, "width": 1920, "height": 1080},
                 "widgets": [{"id": "w1", "type": "kpi-card", "typeVersion": 1, "placement": %s,
                              "data": {"dataset": "vendas.total", "mapping": {"value": "total"}}}]}""".formatted(mode, placement));
    }

    static JsonNode patch(String ops) {
        return JSON.readTree("{\"summary\": \"teste\", \"ops\": " + ops + "}");
    }

    static final String MEDIDOR = """
            {"op": "addWidget", "widget": {"type": "gauge", "typeVersion": 1, "placement": {"lg": {"x": %d, "y": %d, "w": 6, "h": 6}},
             "data": {"dataset": "%s", "mapping": {"value": "realizado", "target": "meta"}}}}""";

    @Test
    void patchValidoDevolveOPainelComIdsProvisorios() {
        PatchValidator.Result r = VALIDATOR.validate(painel("grid"), patch("[" + MEDIDOR.formatted(6, 0, "metas.supervisor") + "]"), CTX);
        assertThat(r.violations()).isEmpty();
        assertThat(r.dashboard().path("widgets").get(1).path("id").asString()).isEqualTo("novo-1");
    }

    // Cenário: Dataset inexistente.
    @Test
    void datasetForaDosVisiveisERecusado() {
        PatchValidator.Result r = VALIDATOR.validate(painel("grid"), patch("[" + MEDIDOR.formatted(6, 0, "metas.diretoria") + "]"), CTX);
        assertThat(r.violations()).extracting(Violation::path, Violation::code).containsExactly(tuple("$.ops[0]", PatchCodes.DATASET));
        assertThat(r.violations().get(0).params()).containsEntry("dataset", "metas.diretoria").containsEntry("widget", "novo-1");
    }

    @Test
    void tipoForaDoCatalogoDaSessaoERecusado() {
        PatchValidator.Result r = VALIDATOR.validate(painel("grid"), patch("""
                [{"op": "addWidget", "widget": {"type": "mapa-3d", "typeVersion": 1, "placement": {"lg": {"x": 6, "y": 0, "w": 6, "h": 6}}}}]"""), CTX);
        assertThat(r.violations()).extracting(Violation::code).containsExactly(PatchCodes.WIDGET_TYPE);
    }

    @Test
    void tipoDesligadoNoTenantSaiDoCatalogo() {
        WidgetTypeCatalog soKpi = WidgetTypeCatalog.parse(JSON.readTree("""
                [{"type": "kpi-card", "typeVersion": 1, "category": "indicator", "aiDescription": "x"},
                 {"type": "gauge", "typeVersion": 1, "category": "indicator", "aiDescription": "y"}]"""), List.of("kpi-card"));
        PatchValidator.Result r = VALIDATOR.validate(painel("grid"), patch("[" + MEDIDOR.formatted(6, 0, "metas.supervisor") + "]"),
                new PatchValidator.Context(soKpi, Set.of("metas.supervisor")));
        assertThat(r.violations()).extracting(Violation::code).containsExactly(PatchCodes.WIDGET_TYPE);
    }

    @Test
    void sobreposicaoNaGradeERecusadaNoCanvasNao() {
        PatchValidator.Result grade = VALIDATOR.validate(painel("grid"), patch("[" + MEDIDOR.formatted(3, 2, "metas.supervisor") + "]"), CTX);
        assertThat(grade.violations()).extracting(Violation::code).containsExactly(PatchCodes.OVERLAP);
        assertThat(grade.violations().get(0).params()).containsEntry("widget", "novo-1").containsEntry("other", "w1")
                .containsEntry("breakpoint", "lg");
        // Encostar não é sobrepor.
        assertThat(VALIDATOR.validate(painel("grid"), patch("[" + MEDIDOR.formatted(6, 0, "metas.supervisor") + "]"), CTX).valid()).isTrue();
        PatchValidator.Result canvas = VALIDATOR.validate(painel("canvas"), patch("""
                [{"op": "addWidget", "widget": {"type": "gauge", "typeVersion": 1, "placement": {"x": 10, "y": 10, "w": 300, "h": 200}}}]"""), CTX);
        assertThat(canvas.violations()).isEmpty();
    }

    @Test
    void grupoSoDePopupNaoContaParaSobreposicao() {
        PatchValidator.Result r = VALIDATOR.validate(painel("grid"), patch("""
                [{"op": "addWidget", "widget": {"type": "group", "typeVersion": 1, "popupOnly": true,
                  "placement": {"lg": {"x": 0, "y": 0, "w": 6, "h": 6}}}}]"""), CTX);
        assertThat(r.violations()).isEmpty();
    }

    @Test
    void painelResultanteForaDoEsquemaViraErroDeEsquemaComARegra() {
        PatchValidator.Result r = VALIDATOR.validate(painel("grid"), patch("""
                [{"op": "addWidget", "widget": {"type": "gauge", "typeVersion": 1}}]"""), CTX);
        assertThat(r.violations()).extracting(Violation::code).containsOnly(PatchCodes.SCHEMA);
        assertThat(r.violations()).anySatisfy(v -> {
            assertThat(v.path()).isEqualTo("$.widgets[1].placement");
            assertThat(v.params()).containsEntry("rule", "required");
        });
    }

    @Test
    void erroDeFormaParaAntesDoEsquema() {
        PatchValidator.Result r = VALIDATOR.validate(painel("grid"), patch("[{\"op\": \"updateWidget\", \"id\": \"w1\", \"set\": {\"type\": \"gauge\"}}]"), CTX);
        assertThat(r.violations()).extracting(Violation::code).containsExactly(PatchCodes.PATH_NOT_ALLOWED);
    }
}
