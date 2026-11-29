package tech.integrall.archboard.core.painel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.painel.modelo.Dashboard;
import tech.integrall.archboard.core.painel.modelo.Layout;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Spec dashboard-model: painel como documento versionado e campos desconhecidos preservados. */
class DashboardFormatTest {

    private static final Path EXEMPLOS = Path.of("../../schema/exemplos");
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final DashboardFormat formato = new DashboardFormat();

    @Test
    void painelDoPrototipoELidoComOsNoveWidgets() throws IOException {
        Dashboard painel = formato.read(exemplo("validos/vendas-do-mes.json"));

        assertThat(painel.getName()).isEqualTo("Vendas do mês");
        assertThat(painel.getLayout().getMode()).isEqualTo(Layout.Mode.GRID);
        assertThat(painel.getWidgets()).extracting(w -> w.getId())
                .containsExactly("w1", "w2", "w3", "w4", "w5", "w6", "w7", "w8", "w9");
        assertThat(painel.getWidgets().get(0).getData().getDataset()).isEqualTo("vendas.total");
    }

    // Cenário: Painel inválido é recusado — widget sem type, com o caminho JSON do campo.
    @Test
    void widgetSemTypeERecusadoComOCaminhoDoCampo() throws IOException {
        String json = exemplo("invalidos/widget-sem-type.json");

        assertThatThrownBy(() -> formato.read(json))
                .isInstanceOfSatisfying(DashboardValidationException.class, e -> assertThat(e.violations())
                        .extracting(Violation::path, Violation::code)
                        .containsExactly(tuple("$.widgets[0].type", ViolationCodes.REQUIRED)));
    }

    @Test
    void violacoesDeRegrasExplicitasSaoAcumuladas() throws IOException {
        ObjectNode doc = (ObjectNode) MAPPER.readTree(exemplo("validos/um-widget.json"));
        doc.put("name", "");
        ((ObjectNode) doc.get("widgets").get(0)).remove("type");

        assertThatThrownBy(() -> formato.read(doc))
                .isInstanceOfSatisfying(DashboardValidationException.class, e -> assertThat(e.violations())
                        .extracting(Violation::path)
                        .containsExactly("$.name", "$.widgets[0].type"));
    }

    @Test
    void textoQueNaoEJsonERecusado() {
        assertThatThrownBy(() -> formato.read("{ painel"))
                .isInstanceOfSatisfying(DashboardValidationException.class, e -> assertThat(e.violations())
                        .extracting(Violation::path, Violation::code)
                        .containsExactly(tuple("$", ViolationCodes.MALFORMED_JSON)));
    }

    @Test
    void versaoMaiorQueAAtualERecusada() throws IOException {
        ObjectNode doc = (ObjectNode) MAPPER.readTree(exemplo("validos/um-widget.json"));
        doc.put("schemaVersion", DashboardFormat.CURRENT_VERSION + 1);

        assertThatThrownBy(() -> formato.read(doc))
                .isInstanceOfSatisfying(DashboardValidationException.class, e -> assertThat(e.violations())
                        .singleElement()
                        .satisfies(v -> {
                            assertThat(v.code()).isEqualTo(ViolationCodes.UNSUPPORTED_VERSION);
                            assertThat(v.params()).containsEntry("current", DashboardFormat.CURRENT_VERSION);
                        }));
    }

    // Cenário: Campo desconhecido sobrevive — na raiz, em objetos aninhados e com valor nulo.
    @Test
    void campoDesconhecidoSobreviveALeituraEAGravacao() throws IOException {
        String original = exemplo("validos/campos-desconhecidos.json");

        String gravado = formato.write(formato.read(original));

        JsonNode antes = MAPPER.readTree(original);
        JsonNode depois = MAPPER.readTree(gravado);
        assertThat(depois.get("x-futuro")).isEqualTo(antes.get("x-futuro"));
        assertThat(depois.at("/layout/x-densidade").asString()).isEqualTo("compacta");
        assertThat(depois.at("/widgets/0/placement/lg/x-ancora").asString()).isEqualTo("topo");
        assertThat(depois.at("/widgets/0/data/x-amostra").asBoolean()).isTrue();
        assertThat(depois.get("widgets").get(0).has("x-anotacao")).as("campo desconhecido com null").isTrue();
        assertThat(depois).isEqualTo(antes);
    }

    @Test
    void gravacaoDevolveDocumentoQueOValidadorAceita() throws IOException {
        Dashboard painel = formato.read(exemplo("validos/vendas-do-mes.json"));

        Dashboard relido = formato.read(formato.write(painel));

        assertThat(relido).isEqualTo(painel);
    }

    private static String exemplo(String nome) throws IOException {
        return Files.readString(EXEMPLOS.resolve(nome));
    }
}
