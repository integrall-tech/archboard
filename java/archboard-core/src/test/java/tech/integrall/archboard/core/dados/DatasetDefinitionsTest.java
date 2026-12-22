package tech.integrall.archboard.core.dados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinition;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinitions;
import tech.integrall.archboard.core.dados.definicao.DatasetType;
import tech.integrall.archboard.core.dados.definicao.ParamOption;
import tech.integrall.archboard.core.dados.definicao.ParamType;
import tech.integrall.archboard.core.dados.definicao.TenantRule;
import tech.integrall.archboard.core.dados.sql.SqlDialect;
import tech.integrall.archboard.core.erro.InvalidDocumentException;
import tech.integrall.archboard.core.painel.Violation;
import tools.jackson.databind.json.JsonMapper;

/** Tarefa 4.1: modelo e validação de definição de dataset (RFC-002, seções 2 e 5). */
class DatasetDefinitionsTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    /** O exemplo da RFC-002, seção 2, com bypassRoles. */
    static final String VENDAS_POR_VENDEDOR = """
            {"key": "vendas.por-vendedor", "name": "Vendas por vendedor", "type": "sql", "connection": "erp-leitura",
             "scope": {"tenant": "required", "user": "by-attribute", "attribute": "vendedorId", "bypassRoles": ["GESTOR"]},
             "params": [{"name": "periodo", "type": "dateRange", "required": true}, {"name": "filial", "type": "string"}],
             "definition": {"sql": "select v.nome as vendedor, sum(p.valor) as total from erp.pedido p join erp.vendedor v on v.id = p.vendedor_id and v.tenant_id = p.tenant_id where p.tenant_id = :tenantId and p.data between :periodo.inicio and :periodo.fim and (:filial is null or p.filial = :filial) and (:scope.vendedorId is null or p.vendedor_id = :scope.vendedorId) group by v.nome order by total desc"},
             "output": [{"field": "vendedor", "type": "string", "role": "dimension"},
                        {"field": "total", "type": "number", "role": "measure", "unit": "BRL", "format": "currency"}],
             "cache": {"ttlSeconds": 300}, "limits": {"maxRows": 500, "timeoutSeconds": 10}}
            """;

    private static DatasetDefinition ler(String json, boolean plataforma) {
        return DatasetDefinitions.parse(MAPPER.readTree(json), plataforma, SqlDialect.POSTGRESQL);
    }

    private static void recusa(String json, boolean plataforma, String caminho, String codigo) {
        assertThatThrownBy(() -> ler(json, plataforma))
                .isInstanceOfSatisfying(InvalidDocumentException.class, e -> assertThat(e.violations())
                        .extracting(Violation::path, Violation::code)
                        .contains(org.assertj.core.groups.Tuple.tuple(caminho, codigo)));
    }

    @Test
    void leOExemploDaRfc() {
        DatasetDefinition d = ler(VENDAS_POR_VENDEDOR, false);

        assertThat(d.type()).isEqualTo(DatasetType.SQL);
        assertThat(d.scope().tenant()).isEqualTo(TenantRule.REQUIRED);
        assertThat(d.scope().attribute()).isEqualTo("vendedorId");
        assertThat(d.scope().bypassRoles()).containsExactly("GESTOR");
        assertThat(d.param("periodo")).hasValueSatisfying(p -> assertThat(p.type()).isEqualTo(ParamType.DATE_RANGE));
        assertThat(d.maxRows()).isEqualTo(500);
    }

    // Cenário: Segunda instrução.
    @Test
    void segundaInstrucaoERecusadaAoSalvar() {
        recusa(VENDAS_POR_VENDEDOR.replace("order by total desc", "order by total desc; delete from erp.pedido"),
                false, "$.definition.sql", "dataset.sql.multiple-statements");
    }

    @Test
    void requiredExigeTenantIdNoSql() {
        recusa(VENDAS_POR_VENDEDOR.replace("p.tenant_id = :tenantId and ", ""), false, "$.definition.sql",
                "dataset.tenant-rule.missing");
    }

    @Test
    void semRegraDeTenantDeclaradaERecusado() {
        recusa(VENDAS_POR_VENDEDOR.replace("\"tenant\": \"required\", ", ""), false, "$.scope.tenant", "required");
    }

    @Test
    void globalSoNaPlataforma() {
        String global = VENDAS_POR_VENDEDOR.replace("\"required\"", "\"global\"");
        recusa(global, false, "$.scope.tenant", "dataset.scope.global-only-platform");
        assertThat(ler(global, true).scope().tenant()).isEqualTo(TenantRule.GLOBAL);
    }

    @Test
    void semRegraDeTenantPodeSerSalvoMasNaoPublica() {
        String none = VENDAS_POR_VENDEDOR.replace("\"required\"", "\"none\"").replace("p.tenant_id = :tenantId and ", "");
        assertThat(ler(none, false).scope().tenant()).isEqualTo(TenantRule.NONE);
    }

    @Test
    void escopoPorAtributoExigeOAtributoNoSql() {
        recusa(VENDAS_POR_VENDEDOR.replace("(:scope.vendedorId is null or p.vendedor_id = :scope.vendedorId) and", "")
                        .replace("and (:scope.vendedorId is null or p.vendedor_id = :scope.vendedorId)", ""),
                false, "$.definition.sql", "dataset.scope.attribute-unused");
    }

    @Test
    void parametroDesconhecidoNoSqlERecusado() {
        recusa(VENDAS_POR_VENDEDOR.replace(":filial is null", ":regiao is null"), false, "$.definition.sql",
                "dataset.sql.unknown-parameter");
        recusa(VENDAS_POR_VENDEDOR.replace(":scope.vendedorId is null", ":scope.outro is null"), false,
                "$.definition.sql", "dataset.sql.unknown-parameter");
    }

    @Test
    void parametroComNomeReservadoERecusado() {
        recusa(VENDAS_POR_VENDEDOR.replace("{\"name\": \"filial\"", "{\"name\": \"tenantId\""), false,
                "$.params[1].name", "dataset.param.reserved");
    }

    @Test
    void instrucaoQueNaoELeituraERecusada() {
        recusa(VENDAS_POR_VENDEDOR.replace("\"sql\": \"select", "\"sql\": \"update erp.pedido set valor = 0 where :tenantId is null and 1 = 0 or exists (select"),
                false, "$.definition.sql", "dataset.sql.not-a-query");
    }

    @Test
    void streamSemTopicoNemCaminho() {
        // A validação completa do stream está em dados.stream.DatasetStreamDefinicaoTest.
        recusa("{\"key\": \"x\", \"name\": \"x\", \"type\": \"stream\", \"connection\": \"c\", \"scope\": {\"tenant\": \"required\"},"
                + " \"definition\": {\"tenantField\": \"$.t\"}}", false, "$.definition", "dataset.stream.topic-or-path");
    }

    @Test
    void datasetEstatico() {
        DatasetDefinition d = ler("{\"key\": \"metas.fixas\", \"name\": \"Metas\", \"type\": \"static\","
                + " \"scope\": {\"tenant\": \"required\"}, \"definition\": {\"rows\": [{\"a\": 1}]}}", false);
        assertThat(d.type()).isEqualTo(DatasetType.STATIC);
        recusa("{\"key\": \"m\", \"name\": \"M\", \"type\": \"static\", \"scope\": {\"tenant\": \"required\"},"
                + " \"definition\": {\"rows\": [1]}}", false, "$.definition.rows[0]", "type");
    }

    @Test
    void estaticoDaPlataformaSoPodeSerGlobal() {
        String estatico = "{\"key\": \"m\", \"name\": \"M\", \"type\": \"static\", \"scope\": {\"tenant\": \"required\"},"
                + " \"definition\": {\"rows\": []}}";
        recusa(estatico, true, "$.scope.tenant", "dataset.static.platform-must-be-global");
        assertThat(ler(estatico.replace("required", "global"), true).scope().tenant()).isEqualTo(TenantRule.GLOBAL);
    }

    @Test
    void limitesPositivos() {
        recusa(VENDAS_POR_VENDEDOR.replace("\"maxRows\": 500", "\"maxRows\": 0"), false, "$.limits.maxRows", "minimum");
    }

    // spec data-access, "Opções de parâmetro"
    private static String estaticoComParametros(String params) {
        return "{\"key\": \"m\", \"name\": \"M\", \"type\": \"static\", \"scope\": {\"tenant\": \"required\"},"
                + " \"params\": " + params + ", \"definition\": {\"rows\": [{\"a\": 1}]}}";
    }

    @Test
    void opcoesDeclaradasNaDefinicao() {
        DatasetDefinition d = ler(estaticoComParametros("[{\"name\": \"dimensoes\", \"type\": \"stringList\","
                + " \"options\": [{\"value\": \"cidade\", \"label\": \"Cidade\"}, {\"value\": \"supervisor\"}]}]"), false);
        assertThat(d.params().get(0).options())
                .containsExactly(new ParamOption("cidade", "Cidade"), new ParamOption("supervisor", null));
    }

    // Cenário: Opção em parâmetro numérico.
    @Test
    void opcaoEmParametroNumericoERecusada() {
        recusa(estaticoComParametros("[{\"name\": \"limite\", \"type\": \"integer\", \"options\": [{\"value\": \"1\"}]}]"),
                false, "$.params[0].options", "dataset.param.options-not-allowed");
    }

    @Test
    void opcaoVaziaOuRepetidaERecusada() {
        recusa(estaticoComParametros("[{\"name\": \"d\", \"type\": \"string\", \"options\": [{\"value\": \"\"}]}]"),
                false, "$.params[0].options[0].value", "required");
        recusa(estaticoComParametros("[{\"name\": \"d\", \"type\": \"string\","
                + " \"options\": [{\"value\": \"a\"}, {\"value\": \"a\"}]}]"), false, "$.params[0].options[1].value", "duplicate");
        recusa(estaticoComParametros("[{\"name\": \"d\", \"type\": \"string\", \"options\": []}]"),
                false, "$.params[0].options", "type");
    }
}
