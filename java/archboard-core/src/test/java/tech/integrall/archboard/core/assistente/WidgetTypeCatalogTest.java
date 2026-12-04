package tech.integrall.archboard.core.assistente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.painel.Violation;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;

/** Catálogo de tipos de widget vindo do frontend (add-design-assistant, 1.5): dado não confiável. */
class WidgetTypeCatalogTest {

    static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void ficamSoOsCamposConhecidosEOsTiposLigados() {
        WidgetTypeCatalog c = WidgetTypeCatalog.parse(JSON.readTree("""
                [{"type": "kpi-card", "typeVersion": 2, "category": "indicator", "aiDescription": "Um número.",
                  "dataContract": {"roles": [{"key": "value", "type": "measure", "required": true}]},
                  "defaultSize": {"grid": {"w": 6, "h": 6}}, "render": "function () {}", "ignorar": "x"},
                 {"type": "iframe", "typeVersion": 1, "category": "content", "aiDescription": "Página externa."}]"""),
                List.of("kpi-card"));
        assertThat(c.contains("kpi-card")).isTrue();
        assertThat(c.contains("iframe")).isFalse();
        ArrayNode json = c.toJson();
        assertThat(json).hasSize(1);
        assertThat(json.get(0).propertyNames()).containsExactlyInAnyOrder(
                "type", "typeVersion", "category", "aiDescription", "dataContract", "defaultSize");
    }

    @Test
    void formaErradaERecusadaComAsViolacoes() {
        assertThatThrownBy(() -> WidgetTypeCatalog.parse(JSON.readTree("""
                [{"type": "kpi-card", "category": "indicator", "aiDescription": "x"},
                 {"type": "kpi-card", "typeVersion": 1, "category": "indicator", "aiDescription": "x"},
                 {"type": "kpi-card", "typeVersion": 1, "category": "indicator", "aiDescription": "y"},
                 {"type": "", "typeVersion": 1, "category": "indicator", "aiDescription": "z", "dataContract": "x"},
                 "texto"]"""), List.of("*")))
                .isInstanceOfSatisfying(WidgetTypeCatalog.InvalidCatalogException.class, e ->
                        assertThat(e.violations()).extracting(Violation::path).containsExactly(
                                "$.widgetTypes[0].typeVersion", "$.widgetTypes[2].type", "$.widgetTypes[3].type",
                                "$.widgetTypes[3].dataContract", "$.widgetTypes[4]"));
        assertThatThrownBy(() -> WidgetTypeCatalog.parse(JSON.readTree("{}"), List.of("*")))
                .isInstanceOf(WidgetTypeCatalog.InvalidCatalogException.class);
    }

    @Test
    void tamanhoAcimaDosLimites() {
        ArrayNode muitos = JSON.createArrayNode();
        for (int i = 0; i <= WidgetTypeCatalog.MAX_TYPES; i++) {
            muitos.addObject().put("type", "t" + i).put("typeVersion", 1).put("category", "c").put("aiDescription", "d");
        }
        assertThatThrownBy(() -> WidgetTypeCatalog.parse(muitos, List.of("*")))
                .isInstanceOfSatisfying(WidgetTypeCatalog.InvalidCatalogException.class, e ->
                        assertThat(e.violations().get(0).code()).isEqualTo(WidgetTypeCatalog.TOO_LARGE));
        ArrayNode longo = JSON.createArrayNode();
        longo.addObject().put("type", "t").put("typeVersion", 1).put("category", "c")
                .put("aiDescription", "x".repeat(WidgetTypeCatalog.MAX_DESCRIPTION + 1));
        assertThatThrownBy(() -> WidgetTypeCatalog.parse(longo, List.of("*")))
                .isInstanceOfSatisfying(WidgetTypeCatalog.InvalidCatalogException.class, e ->
                        assertThat(e.violations()).extracting(Violation::code).containsExactly(WidgetTypeCatalog.TOO_LARGE));
    }
}
