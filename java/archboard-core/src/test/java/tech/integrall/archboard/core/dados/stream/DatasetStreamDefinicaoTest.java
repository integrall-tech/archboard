package tech.integrall.archboard.core.dados.stream;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinitions;
import tech.integrall.archboard.core.erro.InvalidDocumentException;
import tech.integrall.archboard.core.painel.Violation;
import tools.jackson.databind.json.JsonMapper;

/** Gravação de dataset stream (RFC-002, seção 3.2; ADR-011, adendo). */
class DatasetStreamDefinicaoTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static List<String> codigos(String scope, String params, String definition) {
        try {
            DatasetDefinitions.parse(JSON.readTree("{\"key\": \"p.v\", \"name\": \"P\", \"type\": \"stream\", \"connection\": \"c\","
                    + " \"scope\": " + scope + ", \"params\": " + params + ", \"definition\": " + definition + "}"), false, null);
            return List.of();
        } catch (InvalidDocumentException e) {
            return e.violations().stream().map(Violation::code).toList();
        }
    }

    private static final String T = "{\"tenant\": \"required\"}";

    @Test
    void definicoesAceitas() {
        assertThat(codigos(T, "[]", "{\"topic\": \"pedidos/+/novos/#\", \"tenantField\": \"$.tenant\", \"mode\": \"append\", \"window\": 60,"
                + " \"fields\": {\"pedidos\": \"$.total\"}}")).isEmpty();
        assertThat(codigos(T, "[]", "{\"path\": \"/eventos\", \"tenantField\": \"$['tenant']\"}")).isEmpty();
    }

    @Test
    void recusas() {
        assertThat(codigos(T, "[]", "{\"topic\": \"a/b+/c\", \"tenantField\": \"$.t\"}")).contains("dataset.stream.topic");
        assertThat(codigos(T, "[]", "{\"topic\": \"a/#/c\", \"tenantField\": \"$.t\"}")).contains("dataset.stream.topic");
        assertThat(codigos(T, "[]", "{\"topic\": \"a\", \"path\": \"/b\", \"tenantField\": \"$.t\"}")).contains("dataset.stream.topic-or-path");
        assertThat(codigos(T, "[]", "{\"path\": \"//outro/x\", \"tenantField\": \"$.t\"}")).contains("dataset.http.path");
        assertThat(codigos(T, "[]", "{\"topic\": \"a\", \"tenantField\": \"$.t\", \"mode\": \"append\", \"window\": 1001}"))
                .contains("dataset.stream.window");
        assertThat(codigos(T, "[]", "{\"topic\": \"a\", \"tenantField\": \"$.t\", \"format\": \"csv\"}")).contains("enum");
        // Tenant obrigatório sem tenantField; atributo de escopo sem campo; parâmetros de autor.
        assertThat(codigos(T, "[]", "{\"topic\": \"a\"}")).contains("dataset.tenant-rule.missing");
        assertThat(codigos("{\"tenant\": \"required\", \"user\": \"by-attribute\", \"attribute\": \"vendedorId\"}", "[]",
                "{\"topic\": \"a\", \"tenantField\": \"$.t\"}")).contains("dataset.scope.attribute-unused");
        assertThat(codigos(T, "[{\"name\": \"x\", \"type\": \"string\"}]", "{\"topic\": \"a\", \"tenantField\": \"$.t\"}"))
                .contains("dataset.stream.params-unsupported");
    }
}
