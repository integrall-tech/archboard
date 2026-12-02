package tech.integrall.archboard.core.dados.http;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Subconjunto de JSONPath do dataset http (RFC-002, seção 3.1). */
class JsonPathLiteTest {

    private final JsonNode doc = JsonMapper.builder().build().readTree("""
            {"data": {"items": [{"vendedor": {"nome": "Ana"}, "valor": 10, "tags": ["a", "b"]},
                                {"vendedor": {"nome": "Bruno"}, "valor": 20.5}],
                      "total-geral": 30.5}}""");

    private JsonPathLite p(String s) {
        return JsonPathLite.parse(s).orElseThrow();
    }

    @Test
    void caminhosAceitos() {
        assertThat(p("$").eval(doc)).containsExactly(doc);
        assertThat(p("$.data.items[*].valor").eval(doc)).extracting(JsonNode::asDouble).containsExactly(10.0, 20.5);
        assertThat(p("$.data.items[1].vendedor.nome").first(doc)).get().extracting(JsonNode::asString).isEqualTo("Bruno");
        assertThat(p("$['data']['total-geral']").first(doc)).get().extracting(JsonNode::asDouble).isEqualTo(30.5);
        assertThat(p("$.data.items[0].tags[*]").eval(doc)).hasSize(2);
        // Caminho que não existe: nada, sem erro.
        assertThat(p("$.data.nada[3].x").eval(doc)).isEmpty();
        assertThat(p("$.data.items[9]").first(doc)).isEmpty();
    }

    @Test
    void caminhosRecusados() {
        for (String s : new String[] {"data.items", "$..valor", "$.data[?(@.v>1)]", "$.", "$[", "$['a", "$[-1]", "$.a b", "$['a'b']"}) {
            assertThat(JsonPathLite.parse(s)).as(s).isEmpty();
        }
    }
}
