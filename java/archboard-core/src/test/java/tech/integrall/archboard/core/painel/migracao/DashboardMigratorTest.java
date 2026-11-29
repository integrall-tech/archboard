package tech.integrall.archboard.core.painel.migracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.painel.DashboardValidationException;
import tech.integrall.archboard.core.painel.Violation;
import tech.integrall.archboard.core.painel.ViolationCodes;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Spec dashboard-model, requisito "Migração de formato na leitura". Hoje só existe a versão 1; a
 * cadeia aqui é de teste (versão atual 3) e prova a infraestrutura que as próximas versões vão usar.
 */
class DashboardMigratorTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final List<String> aplicadas = new ArrayList<>();

    /** v1 → v2: "title" passa a se chamar "name". */
    private final FormatMigration v1ParaV2 = migracao(1, doc -> {
        doc.set("name", doc.remove("title"));
        return doc;
    });

    /** v2 → v3: "refresh" numérico vira objeto. */
    private final FormatMigration v2ParaV3 = migracao(2, doc -> {
        JsonNode refresh = doc.remove("refresh");
        doc.putObject("refresh").set("intervalSeconds", refresh);
        return doc;
    });

    private FormatMigration migracao(int from, java.util.function.UnaryOperator<ObjectNode> corpo) {
        return new FormatMigration() {
            @Override
            public int fromVersion() {
                return from;
            }

            @Override
            public ObjectNode migrate(ObjectNode dashboard) {
                aplicadas.add(from + "->" + (from + 1));
                return corpo.apply(dashboard);
            }
        };
    }

    // Cenário: Painel antigo é lido — migrações aplicadas em sequência até a versão atual.
    @Test
    void painelAntigoPassaPorTodasAsMigracoesEmOrdem() {
        DashboardMigrator migrador = new DashboardMigrator(3, List.of(v2ParaV3, v1ParaV2));
        ObjectNode v1 = json("""
                {"schemaVersion": 1, "title": "Antigo", "refresh": 60, "x-futuro": {"a": 1}}
                """);

        JsonNode migrado = migrador.migrate(v1);

        assertThat(aplicadas).containsExactly("1->2", "2->3");
        assertThat(migrado.get("schemaVersion").intValue()).isEqualTo(3);
        assertThat(migrado.get("name").asString()).isEqualTo("Antigo");
        assertThat(migrado.at("/refresh/intervalSeconds").intValue()).isEqualTo(60);
        assertThat(migrado.get("x-futuro")).as("campo desconhecido").isEqualTo(v1.get("x-futuro"));
    }

    @Test
    void painelIntermediarioAplicaSoAsMigracoesQueFaltam() {
        DashboardMigrator migrador = new DashboardMigrator(3, List.of(v1ParaV2, v2ParaV3));

        migrador.migrate(json("""
                {"schemaVersion": 2, "name": "Meio", "refresh": 30}
                """));

        assertThat(aplicadas).containsExactly("2->3");
    }

    @Test
    void painelNaVersaoAtualNaoEMigrado() {
        DashboardMigrator migrador = new DashboardMigrator(3, List.of(v1ParaV2, v2ParaV3));
        ObjectNode atual = json("""
                {"schemaVersion": 3, "name": "Atual"}
                """);

        assertThat(migrador.migrate(atual)).isSameAs(atual);
        assertThat(aplicadas).isEmpty();
    }

    @Test
    void documentoRecebidoNaoEAlterado() {
        DashboardMigrator migrador = new DashboardMigrator(3, List.of(v1ParaV2, v2ParaV3));
        ObjectNode v1 = json("""
                {"schemaVersion": 1, "title": "Antigo", "refresh": 60}
                """);
        ObjectNode copia = v1.deepCopy();

        migrador.migrate(v1);

        assertThat(v1).isEqualTo(copia);
    }

    @Test
    void versaoFuturaERecusada() {
        DashboardMigrator migrador = new DashboardMigrator(3, List.of(v1ParaV2, v2ParaV3));

        assertThatThrownBy(() -> migrador.migrate(json("""
                {"schemaVersion": 4}
                """)))
                .isInstanceOfSatisfying(DashboardValidationException.class, e -> assertThat(e.violations())
                        .extracting(Violation::code)
                        .containsExactly(ViolationCodes.UNSUPPORTED_VERSION));
    }

    @Test
    void versaoZeroNaoTemMigracao() {
        DashboardMigrator migrador = new DashboardMigrator(3, List.of(v1ParaV2, v2ParaV3));

        assertThatThrownBy(() -> migrador.migrate(json("""
                {"schemaVersion": 0}
                """)))
                .isInstanceOfSatisfying(DashboardValidationException.class, e -> assertThat(e.violations())
                        .extracting(Violation::code)
                        .containsExactly(ViolationCodes.UNKNOWN_VERSION));
    }

    @Test
    void semSchemaVersionInteiroPassaParaOValidadorAcusar() {
        DashboardMigrator migrador = new DashboardMigrator(3, List.of(v1ParaV2, v2ParaV3));
        ObjectNode semVersao = json("""
                {"name": "Sem versão"}
                """);

        assertThat(migrador.migrate(semVersao)).isSameAs(semVersao);
    }

    @Test
    void cadeiaComBuracoERecusada() {
        assertThatThrownBy(() -> new DashboardMigrator(3, List.of(v2ParaV3)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cadeiaComMigracaoRepetidaERecusada() {
        assertThatThrownBy(() -> new DashboardMigrator(3, List.of(v1ParaV2, v1ParaV2)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static ObjectNode json(String texto) {
        return (ObjectNode) MAPPER.readTree(texto);
    }
}
