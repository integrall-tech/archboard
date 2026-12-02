package tech.integrall.archboard.core.dados.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinition;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinitions;
import tech.integrall.archboard.core.dados.definicao.DatasetType;
import tech.integrall.archboard.core.erro.InvalidDocumentException;
import tech.integrall.archboard.core.painel.Violation;
import tools.jackson.databind.json.JsonMapper;

/** Gravação de dataset http: método, caminho, variáveis, regra de tenant (spec realtime-data; ADR-025). */
class DatasetHttpDefinicaoTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static String doc(String scope, String params, String definition) {
        return "{\"key\": \"erp.vendas\", \"name\": \"Vendas\", \"type\": \"http\", \"connection\": \"erp.api\","
                + " \"scope\": " + scope + ", \"params\": " + params + ", \"definition\": " + definition + "}";
    }

    private static DatasetDefinition parse(String json) {
        return DatasetDefinitions.parse(JSON.readTree(json), false, null);
    }

    private static List<String> codigos(String json) {
        try {
            parse(json);
            return List.of();
        } catch (InvalidDocumentException e) {
            return e.violations().stream().map(Violation::code).toList();
        }
    }

    private static final String TENANT = "{\"tenant\": \"required\"}";
    private static final String PERIODO = "[{\"name\": \"periodo\", \"type\": \"dateRange\", \"required\": true}]";

    @Test
    void definicaoCompletaAceita() {
        DatasetDefinition d = parse(doc(TENANT, PERIODO, """
                {"method": "POST", "path": "/v1/vendas?inicio={{periodo.inicio}}&fim={{periodo.fim}}",
                 "headers": {"X-Empresa": "{{tenantId}}"}, "body": {"tenant": "{{tenantId}}"},
                 "resultPath": "$.data.items[*]", "fields": {"vendedor": "$.vendedor.nome", "total": "$.valor"}}"""));
        assertThat(d.type()).isEqualTo(DatasetType.HTTP);
        assertThat(d.connection()).isEqualTo("erp.api");
    }

    // Cenário: Método de escrita.
    @Test
    void metodosDeEscritaRecusados() {
        for (String m : List.of("PUT", "PATCH", "DELETE")) {
            assertThat(codigos(doc(TENANT, "[]", "{\"method\": \"" + m + "\", \"path\": \"/x?t={{tenantId}}\"}")))
                    .contains("dataset.http.method");
        }
    }

    // Cenário: Host vindo de variável — o caminho é relativo à URL base da conexão.
    @Test
    void caminhoNaoMudaOHost() {
        for (String path : List.of("//outro.host/x", "https://outro.host/x", "x", "/a b", "/x#frag")) {
            assertThat(codigos(doc(TENANT, "[]", "{\"path\": \"" + path + "?t={{tenantId}}\"}"))).as(path)
                    .contains("dataset.http.path");
        }
    }

    @Test
    void variaveisRegraDeTenantECabecalhos() {
        assertThat(codigos(doc(TENANT, "[]", "{\"path\": \"/x?a={{desconhecido}}&t={{tenantId}}\"}")))
                .contains("dataset.http.unknown-variable");
        assertThat(codigos(doc(TENANT, "[]", "{\"path\": \"/x\"}"))).contains("dataset.tenant-rule.missing");
        assertThat(codigos(doc(TENANT, "[]", "{\"path\": \"/x?t={{tenantId}}\", \"headers\": {\"Host\": \"a\"}}")))
                .contains("dataset.http.header");
        assertThat(codigos(doc(TENANT, "[]", "{\"path\": \"/x?t={{tenantId}}\", \"body\": {}}")))
                .contains("dataset.http.body-without-post");
        assertThat(codigos(doc(TENANT, "[]", "{\"path\": \"/x?t={{tenantId}}\", \"resultPath\": \"$..x\"}")))
                .contains("dataset.http.json-path");
        // Escopo por atributo: a variável do atributo precisa aparecer.
        String porAtributo = "{\"tenant\": \"required\", \"user\": \"by-attribute\", \"attribute\": \"vendedorId\"}";
        assertThat(codigos(doc(porAtributo, "[]", "{\"path\": \"/x?t={{tenantId}}\"}"))).contains("dataset.scope.attribute-unused");
        assertThat(codigos(doc(porAtributo, "[]", "{\"path\": \"/x?t={{tenantId}}&v={{scope.vendedorId}}\"}"))).isEmpty();
    }

    @Test
    void semConexaoRecusado() {
        assertThatThrownBy(() -> parse("{\"key\": \"x\", \"name\": \"x\", \"type\": \"http\", \"scope\": " + TENANT
                + ", \"definition\": {\"path\": \"/x?t={{tenantId}}\"}}")).isInstanceOf(InvalidDocumentException.class);
    }
}
