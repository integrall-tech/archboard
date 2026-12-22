package tech.integrall.archboard.core.dados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tech.integrall.archboard.core.dados.definicao.ParamOption;
import tech.integrall.archboard.core.dados.definicao.ParamSpec;
import tech.integrall.archboard.core.dados.definicao.ParamType;
import tech.integrall.archboard.core.dados.execucao.CallParams;
import tech.integrall.archboard.core.dados.execucao.DataQueryException;
import tech.integrall.archboard.core.dados.execucao.DateRange;
import tools.jackson.databind.json.JsonMapper;

/** Passo 4 da RFC-002: parâmetros validados; reservados recusados (spec data-access). */
class CallParamsTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final List<ParamSpec> DECLARADOS = List.of(
            new ParamSpec("periodo", ParamType.DATE_RANGE, true), new ParamSpec("filial", ParamType.STRING, false),
            new ParamSpec("limite", ParamType.INTEGER, false), new ParamSpec("lojas", ParamType.STRING_LIST, false));

    private static Map<String, Object> valida(String json) {
        return CallParams.validate(MAPPER.readTree(json), DECLARADOS);
    }

    private static void recusa(String json, String codigo) {
        assertThatThrownBy(() -> valida(json)).isInstanceOfSatisfying(DataQueryException.class,
                e -> assertThat(e.code()).isEqualTo(codigo));
    }

    @Test
    void converteOsTipos() {
        Map<String, Object> v = valida("{\"periodo\": {\"inicio\": \"2026-11-01\", \"fim\": \"2026-11-30\"},"
                + " \"limite\": 10, \"lojas\": [\"a\", \"b\"]}");

        assertThat(v.get("periodo")).isEqualTo(new DateRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)));
        assertThat(v.get("limite")).isEqualTo(10L);
        assertThat(v.get("lojas")).isEqualTo(List.of("a", "b"));
        assertThat(v).doesNotContainKey("filial");
    }

    // Cenário: Cliente tenta informar o tenant.
    @ParameterizedTest
    @ValueSource(strings = {"tenantId", "userId", "scope", "scope.vendedorId"})
    void parametroReservadoERecusado(String nome) {
        recusa("{\"periodo\": {\"inicio\": \"2026-11-01\", \"fim\": \"2026-11-30\"}, \"" + nome + "\": \"x\"}",
                DataQueryException.PARAM_RESERVED);
    }

    @Test
    void desconhecidoObrigatorioETipo() {
        recusa("{\"periodo\": {\"inicio\": \"2026-11-01\", \"fim\": \"2026-11-30\"}, \"sql\": \"select 1\"}",
                DataQueryException.PARAM_UNKNOWN);
        recusa("{}", DataQueryException.PARAM_REQUIRED);
        recusa("{\"periodo\": \"novembro\"}", DataQueryException.PARAM_INVALID);
        recusa("{\"periodo\": {\"inicio\": \"2026-11-30\", \"fim\": \"2026-11-01\"}}", DataQueryException.PARAM_INVALID);
        recusa("{\"periodo\": {\"inicio\": \"2026-11-01\", \"fim\": \"2026-11-30\"}, \"limite\": \"10\"}",
                DataQueryException.PARAM_INVALID);
    }

    @Test
    void formaCanonicaIndependeDaOrdem() {
        assertThat(CallParams.canonical(Map.of("b", 1, "a", 2))).isEqualTo(CallParams.canonical(Map.of("a", 2, "b", 1)));
    }

    // spec data-access, "Opções de parâmetro"
    private static final List<ParamSpec> COM_OPCOES = List.of(
            new ParamSpec("dimensoes", ParamType.STRING_LIST, false,
                    List.of(new ParamOption("cidade", "Cidade"), new ParamOption("supervisor", "Supervisor"))),
            new ParamSpec("ordem", ParamType.STRING, false, List.of(new ParamOption("valor", null))));

    // Cenário: Dimensão fora da lista.
    @Test
    void valorForaDasOpcoesERecusado() {
        assertThatThrownBy(() -> CallParams.validate(MAPPER.readTree("{\"dimensoes\": [\"cidade\", \"regiao\"]}"), COM_OPCOES))
                .isInstanceOfSatisfying(DataQueryException.class, e -> {
                    assertThat(e.code()).isEqualTo(DataQueryException.PARAM_INVALID_OPTION);
                    assertThat(e.params()).containsEntry("name", "dimensoes").containsEntry("value", "regiao");
                });
        assertThatThrownBy(() -> CallParams.validate(MAPPER.readTree("{\"ordem\": \"nome\"}"), COM_OPCOES))
                .isInstanceOfSatisfying(DataQueryException.class,
                        e -> assertThat(e.code()).isEqualTo(DataQueryException.PARAM_INVALID_OPTION));
    }

    @Test
    void valoresDasOpcoesPassamNaOrdemEnviada() {
        Map<String, Object> v = CallParams.validate(
                MAPPER.readTree("{\"dimensoes\": [\"supervisor\", \"cidade\"], \"ordem\": \"valor\"}"), COM_OPCOES);
        assertThat(v.get("dimensoes")).isEqualTo(List.of("supervisor", "cidade"));
        assertThat(v.get("ordem")).isEqualTo("valor");
    }

    @Test
    void contratoDoProviderComOpcaoEmTipoErradoERecusado() {
        assertThatThrownBy(() -> new ParamSpec("n", ParamType.INTEGER, false, List.of(new ParamOption("1", null))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ParamSpec("n", ParamType.STRING, false,
                List.of(new ParamOption("a", null), new ParamOption("a", "A")))).isInstanceOf(IllegalArgumentException.class);
    }
}
