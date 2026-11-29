package tech.integrall.archboard.core.painel;

import static org.assertj.core.api.Assertions.assertThat;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Prova que o validador do núcleo e o JSON Schema canônico concordam (ADR-016, item 4; tarefa 2.5).
 * O networknt entra só aqui, em escopo de teste.
 */
class ConcordanciaComEsquemaTest {

    /** O teste roda com o diretório do módulo como pasta de trabalho. */
    private static final Path SCHEMA_DIR = Path.of("../../schema");
    private static final Path SCHEMA_FILE = SCHEMA_DIR.resolve("painel/dashboard.v1.schema.json");
    private static final Path EXEMPLOS = SCHEMA_DIR.resolve("exemplos");

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final Schema ESQUEMA = carregarEsquema();

    private final DashboardValidator validador = new DashboardValidator(DashboardFormat.CURRENT_VERSION);

    private static Schema carregarEsquema() {
        try {
            String texto = Files.readString(SCHEMA_FILE);
            return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(texto);
        } catch (IOException e) {
            throw new IllegalStateException("esquema não encontrado em " + SCHEMA_FILE.toAbsolutePath(), e);
        }
    }

    static Stream<Path> validos() throws IOException {
        return arquivos("validos");
    }

    static Stream<Path> invalidos() throws IOException {
        return arquivos("invalidos");
    }

    static Stream<Path> invalidosSemanticos() throws IOException {
        return arquivos("invalidos-semanticos");
    }

    private static Stream<Path> arquivos(String pasta) throws IOException {
        List<Path> lista;
        try (Stream<Path> s = Files.list(EXEMPLOS.resolve(pasta))) {
            lista = s.filter(p -> p.toString().endsWith(".json")).sorted().toList();
        }
        assertThat(lista).as("corpus %s vazio", pasta).isNotEmpty();
        return lista.stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("validos")
    void validoParaOsDois(Path arquivo) throws IOException {
        JsonNode doc = ler(arquivo);
        assertThat(errosDoEsquema(doc)).as("esquema").isEmpty();
        assertThat(validador.validate(doc).violations()).as("núcleo").isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidos")
    void invalidoParaOsDois(Path arquivo) throws IOException {
        JsonNode doc = ler(arquivo);
        assertThat(errosDoEsquema(doc)).as("esquema").isNotEmpty();
        assertThat(validador.validateStructure(doc).violations()).as("núcleo, fase estrutural").isNotEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidosSemanticos")
    void regraDoNucleoForaDoEsquema(Path arquivo) throws IOException {
        JsonNode doc = ler(arquivo);
        assertThat(errosDoEsquema(doc)).as("esquema").isEmpty();
        assertThat(validador.validateStructure(doc).violations()).as("núcleo, fase estrutural").isEmpty();
        assertThat(validador.validate(doc).violations()).as("núcleo, validação completa").isNotEmpty();
    }

    /**
     * O veredito igual não basta: um arquivo pode ser inválido por motivo diferente do que o nome diz.
     * Aqui o núcleo tem de acusar exatamente o caminho e o código de {@code invalidos-esperado.json}.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidos")
    void nucleoAcusaOMotivoEsperado(Path arquivo) throws IOException {
        JsonNode esperado = ESPERADO.get(arquivo.getFileName().toString());
        assertThat(esperado).as("%s sem entrada em invalidos-esperado.json", arquivo.getFileName()).isNotNull();
        assertThat(validador.validateStructure(ler(arquivo)).violations())
                .extracting(Violation::path, Violation::code)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(
                        esperado.get("path").asString(), esperado.get("code").asString()));
    }

    @Test
    void manifestoCobreSoArquivosExistentes() throws IOException {
        List<String> nomes = invalidos().map(p -> p.getFileName().toString()).toList();
        assertThat(ESPERADO.propertyNames()).containsExactlyInAnyOrderElementsOf(nomes);
    }

    private static final JsonNode ESPERADO = lerManifesto();

    private static JsonNode lerManifesto() {
        try {
            return MAPPER.readTree(Files.readString(EXEMPLOS.resolve("invalidos-esperado.json")));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<Error> errosDoEsquema(JsonNode doc) {
        return ESQUEMA.validate(doc);
    }

    private static JsonNode ler(Path arquivo) throws IOException {
        return MAPPER.readTree(Files.readString(arquivo));
    }
}
