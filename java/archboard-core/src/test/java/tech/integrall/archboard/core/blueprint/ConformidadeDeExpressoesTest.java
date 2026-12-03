package tech.integrall.archboard.core.blueprint;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Suíte de conformidade da linguagem de expressões no interpretador Java (ADR-008; tarefa 1.5). O interpretador
 * TypeScript roda o mesmo arquivo: um resultado diferente falha o CI.
 */
class ConformidadeDeExpressoesTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Path SUITE = Path.of("../../schema/expressoes/conformidade.json");

    @TestFactory
    Stream<DynamicTest> suite() throws IOException {
        JsonNode suite = JSON.readTree(Files.readString(SUITE));
        JsonNode padrao = suite.path("limites");
        List<DynamicTest> testes = new ArrayList<>();
        for (JsonNode c : suite.path("casos")) {
            testes.add(DynamicTest.dynamicTest(c.path("nome").asString(), () -> {
                JsonNode lim = c.has("limites") ? c.path("limites") : JSON.createObjectNode();
                LimitesDeExpressao limites = new LimitesDeExpressao(
                        lim.path("profundidade").asInt(padrao.path("profundidade").asInt()),
                        lim.path("operacoes").asInt(padrao.path("operacoes").asInt()),
                        lim.path("lista").asInt(padrao.path("lista").asInt()));
                Object valor = Expressoes.normal(JSON.convertValue(c.get("valor"), Object.class));
                @SuppressWarnings("unchecked")
                Map<String, ?> variaveis = (Map<String, ?>) Expressoes.normal(JSON.convertValue(c.get("variaveis"), Object.class));
                String obtido;
                try {
                    Object r = Expressoes.compilar(c.path("expr").asString(), limites).avaliar(valor, variaveis, limites);
                    obtido = "resultado " + canonico(r);
                } catch (ErroDeExpressao e) {
                    obtido = "erro " + e.tipo().name().toLowerCase(java.util.Locale.ROOT) + " " + e.motivo();
                }
                String esperado = c.has("erro")
                        ? "erro " + c.path("erro").path("tipo").asString() + " " + c.path("erro").path("motivo").asString()
                        : "resultado " + canonico(Expressoes.normal(JSON.convertValue(c.get("resultado"), Object.class)));
                assertThat(obtido).as(c.path("expr").asString()).isEqualTo(esperado);
            }));
        }
        return testes.stream();
    }

    /** Texto canônico de um valor, com números comparados pelo valor (0.0 e -0.0 iguais). */
    private static String canonico(Object v) {
        if (v instanceof Double d) {
            return d == 0 ? "0.0" : Double.toString(d);
        }
        if (v instanceof List<?> l) {
            return l.stream().map(ConformidadeDeExpressoesTest::canonico).toList().toString();
        }
        if (v instanceof Map<?, ?> m) {
            return new java.util.TreeMap<>(m).toString();
        }
        return v instanceof String s ? "\"" + s + "\"" : Objects.toString(v);
    }

    @Test
    void validarDevolveOErroSemLancar() {
        assertThat(Expressoes.validar("valor.total > 1", LimitesDeExpressao.PADRAO)).isNull();
        assertThat(Expressoes.validar("window.x", LimitesDeExpressao.PADRAO).motivo()).isEqualTo("nome-desconhecido");
    }

    @Test
    void hojeEAgoraNoFormatoDaReferencia() {
        assertThat((String) Expressoes.compilar("hoje()", LimitesDeExpressao.PADRAO).avaliar(null, Map.of(), LimitesDeExpressao.PADRAO))
                .matches("\\d{4}-\\d{2}-\\d{2}");
        assertThat(Expressoes.numeroEmTexto(1.5e-7)).isEqualTo("0.00000015");
        assertThat(Expressoes.numeroEmTexto(1e21)).isEqualTo("1000000000000000000000");
    }
}
