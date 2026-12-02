package tech.integrall.archboard.core.painel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** ADR-022 e spec dashboard-model, "Widget pai validado": o motivo exato de cada exemplo semântico. */
class WidgetPaiTest {

    private static final Path SEMANTICOS = Path.of("../../schema/exemplos/invalidos-semanticos");
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private final DashboardValidator validador = new DashboardValidator(1);

    private List<Violation> violacoes(String arquivo) throws IOException {
        JsonNode doc = MAPPER.readTree(Files.readString(SEMANTICOS.resolve(arquivo)));
        return validador.validate(doc).violations();
    }

    @Test
    void paiInexistente() throws IOException {
        assertThat(violacoes("pai-inexistente.json")).extracting(Violation::path, Violation::code, Violation::params)
                .containsExactly(tuple("$.widgets[0].parent.id", "widget.parent.not-found", Map.of("value", "nao-existe")));
    }

    @Test
    void paiQueNaoEEstrutura() throws IOException {
        assertThat(violacoes("pai-nao-estrutura.json")).extracting(Violation::path, Violation::code, Violation::params)
                .containsExactly(tuple("$.widgets[1].parent.id", "widget.parent.not-structure", Map.of("type", "kpi-card")));
    }

    // Cenário: Ciclo.
    @Test
    void cicloEAcusadoNosDoisWidgets() throws IOException {
        assertThat(violacoes("pai-ciclo.json")).extracting(Violation::path, Violation::code)
                .containsExactly(tuple("$.widgets[0].parent.id", "widget.parent.cycle"),
                        tuple("$.widgets[1].parent.id", "widget.parent.cycle"));
    }

    @Test
    void maisDeTresNiveisDeEstrutura() throws IOException {
        // c4 está sob três estruturas (permitido); o kpi, sob quatro.
        assertThat(violacoes("pai-profundo.json")).extracting(Violation::path, Violation::code, Violation::params)
                .containsExactly(tuple("$.widgets[4].parent.id", "widget.parent.too-deep", Map.of("limit", 3)));
    }

    @Test
    void slotForaDasAbasDeclaradas() throws IOException {
        assertThat(violacoes("pai-slot-desconhecido.json")).extracting(Violation::path, Violation::code, Violation::params)
                .containsExactly(tuple("$.widgets[1].parent.slot", "widget.parent.slot-unknown",
                        Map.of("value", "metas", "allowed", List.of("vendas"))));
    }

    @Test
    void filhoDeCarrosselSemSlot() throws IOException {
        assertThat(violacoes("pai-slot-ausente.json")).extracting(Violation::path, Violation::code)
                .containsExactly(tuple("$.widgets[1].parent.slot", "widget.parent.slot-unknown"));
    }

    @Test
    void estruturasValidasPreservamOsCamposNovos() throws IOException {
        JsonNode doc = MAPPER.readTree(Files.readString(Path.of("../../schema/exemplos/validos/estruturas.json")));
        var resultado = validador.validate(doc);
        assertThat(resultado.violations()).isEmpty();
        var k1 = resultado.dashboard().getWidgets().get(1);
        assertThat(k1.getParent().getSlot()).isEqualTo("vendas");
        assertThat(k1.getStyle().getBorderWidth()).isEqualTo(1);
        assertThat(k1.getStyle().getShowTitle()).isFalse();
        assertThat(resultado.dashboard().getWidgets().get(2).getInteractions().get(0).getVariable()).isEqualTo("familia");
    }

    // Cenário: Grupo no canvas (ADR-022, item 7).
    @Test
    void noCanvasFilhoDeGrupoUsaPixelsRelativosAoPai() throws IOException {
        JsonNode doc = MAPPER.readTree(Files.readString(Path.of("../../schema/exemplos/validos/telao-estruturas.json")));
        var resultado = validador.validate(doc);
        assertThat(resultado.violations()).isEmpty();
        var filho = resultado.dashboard().getWidgets().get(5);
        assertThat(filho.getParent().getId()).isEqualTo("kpis");
        assertThat(filho.getPlacement().getX()).isEqualTo(464);

        // O mesmo filho com posição de grade é recusado: no canvas, todo widget usa pixels.
        var comGrade = (tools.jackson.databind.node.ObjectNode) doc.deepCopy();
        ((tools.jackson.databind.node.ObjectNode) comGrade.get("widgets").get(5)).set("placement",
                MAPPER.readTree("{\"lg\": {\"x\": 0, \"y\": 0, \"w\": 6, \"h\": 6}}"));
        assertThat(validador.validate(comGrade).violations()).extracting(Violation::path)
                .contains("$.widgets[5].placement.x", "$.widgets[5].placement.y");
    }
}
