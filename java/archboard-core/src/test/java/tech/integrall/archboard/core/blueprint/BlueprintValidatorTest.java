package tech.integrall.archboard.core.blueprint;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tech.integrall.archboard.core.painel.Violation;
import tech.integrall.archboard.core.painel.modelo.Dashboard;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Validação do grafo do blueprint (spec blueprint, "Validação do grafo" e "Navegação restrita"; RFC-004, seção 1.3). */
class BlueprintValidatorTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final BlueprintValidator.Contexto CTX = new BlueprintValidator.Contexto(LimitesDeExpressao.PADRAO, 30,
            List.of("clientes.detalhe"), List.of());

    private static ObjectNode exemplo() throws IOException {
        return (ObjectNode) JSON.readTree(Files.readString(Path.of("../../schema/exemplos/validos/blueprint-completo.json")));
    }

    private static List<Violation> validar(ObjectNode doc, boolean publicacao) {
        Dashboard d = new DashboardFormat().read(doc.toString());
        return BlueprintValidator.validar(d, CTX, publicacao);
    }

    /** O exemplo completo com uma mudança, validado ao salvar. */
    private static List<Violation> com(Consumer<ObjectNode> mudar) throws IOException {
        ObjectNode doc = exemplo();
        mudar.accept(doc);
        return validar(doc, false);
    }

    private static ArrayNode nos(ObjectNode doc) {
        return (ArrayNode) doc.path("blueprint").path("nodes");
    }

    private static ArrayNode ligacoes(ObjectNode doc) {
        return (ArrayNode) doc.path("blueprint").path("edges");
    }

    private static ObjectNode no(String json) {
        return (ObjectNode) JSON.readTree(json);
    }

    // Tarefa 5.1: o exemplo completo tem um nó de cada tipo, e cada um é válido ao salvar e ao publicar.
    @Test
    void exemploTemUmNoDeCadaTipo() throws IOException {
        List<String> tipos = new java.util.ArrayList<>();
        nos(exemplo()).forEach(n -> tipos.add(n.path("kind").asString()));
        assertThat(tipos).containsExactlyInAnyOrder("widget", "condition", "popup", "variable", "timer", "widget", "transform",
                "visibility", "navigate", "stream");
    }

    // Tarefa 5.1: sem a configuração obrigatória, cada tipo é recusado no campo que falta.
    @ParameterizedTest(name = "{0} sem {2}")
    @CsvSource({
        "widget, 0, ref",
        "condition, 1, expr",
        "popup, 2, target",
        "variable, 3, key",
        "timer, 4, intervalSeconds",
        "transform, 6, expr",
        "visibility, 7, targets",
        "navigate, 8, target",
        "stream, 9, ref",
    })
    void umTestePorTipoDeNo(String tipo, int indice, String campo) throws IOException {
        ObjectNode doc = exemplo();
        ObjectNode n = (ObjectNode) nos(doc).get(indice);
        assertThat(n.path("kind").asString()).isEqualTo(tipo);
        n.remove(campo);
        assertThat(validar(doc, false)).extracting(Violation::path, Violation::code)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("$.blueprint.nodes[" + indice + "]." + campo, BlueprintValidator.NODE_CONFIG));
    }

    @Test
    void exemploCompletoValidoAoSalvarEAoPublicar() throws IOException {
        assertThat(validar(exemplo(), false)).isEmpty();
        assertThat(validar(exemplo(), true)).isEmpty();
    }

    // Cenário: Widget removido — salvar deixa; publicar bloqueia e aponta os nós órfãos.
    @Test
    void widgetRemovidoBloqueiaSoAPublicacao() throws IOException {
        ObjectNode doc = exemplo();
        ArrayNode widgets = (ArrayNode) doc.path("widgets");
        for (int i = widgets.size() - 1; i >= 0; i--) {
            if (widgets.get(i).path("id").asString().equals("w7")) {
                widgets.remove(i);
            }
        }
        assertThat(validar(doc, false)).isEmpty();
        assertThat(validar(doc, true)).extracting(Violation::path, Violation::code)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("$.blueprint.nodes[0].ref", BlueprintValidator.NODE_ORPHAN));
    }

    // Cenário: Ciclo direto — variable ligado de volta à própria entrada sem timer.
    @Test
    void cicloSemTimerRecusadoComTimerAceito() throws IOException {
        assertThat(com(d -> ligacoes(d).add(no("{\"from\": \"n4:changed\", \"to\": \"n4:set\"}"))))
                .extracting(Violation::code).containsExactly(BlueprintValidator.CYCLE);
        assertThat(com(d -> {
            ligacoes(d).add(no("{\"from\": \"n7:out\", \"to\": \"n2:in\"}"));
            ligacoes(d).add(no("{\"from\": \"n2:true\", \"to\": \"n7:in\"}"));
        })).extracting(Violation::code).containsExactly(BlueprintValidator.CYCLE);
        // Pelo timer, o ciclo vale (o timer dispara de novo o que o liga).
        assertThat(com(d -> {
            ligacoes(d).add(no("{\"from\": \"n6:recarregou\", \"to\": \"n5:start\"}"));
        })).isEmpty();
    }

    // Cenários: Endereço externo; rota fora da lista.
    @Test
    void navegacaoSoParaRotaDeclarada() throws IOException {
        assertThat(com(d -> ((ObjectNode) nos(d).get(8).path("target")).put("route", "https://phishing.example/login")))
                .extracting(Violation::path, Violation::code)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("$.blueprint.nodes[8].target.route", BlueprintValidator.ROUTE));
        assertThat(com(d -> ((ObjectNode) nos(d).get(8).path("target")).put("type", "group")))
                .extracting(Violation::code).containsExactly(BlueprintValidator.NODE_CONFIG);
    }

    // Cenário: Tentativa de acesso ao navegador — o núcleo recusa salvar.
    @Test
    void expressaoInvalidaAoSalvar() throws IOException {
        List<Violation> v = com(d -> ((ObjectNode) nos(d).get(1)).put("expr", "window.location"));
        assertThat(v).extracting(Violation::path, Violation::code)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("$.blueprint.nodes[1].expr", BlueprintValidator.EXPRESSION));
        assertThat(v.get(0).params()).containsEntry("reason", "nome-desconhecido");
        assertThat(com(d -> ((ObjectNode) nos(d).get(8).path("target").path("params")).put("id", "valor.constructor")))
                .extracting(Violation::code).containsExactly(BlueprintValidator.EXPRESSION);
    }

    @Test
    void portasLigacoesEConfiguracao() throws IOException {
        assertThat(com(d -> ligacoes(d).add(no("{\"from\": \"n2:talvez\", \"to\": \"n3:open\"}"))))
                .extracting(Violation::code).containsExactly(BlueprintValidator.EDGE_PORT);
        // Porta de entrada usada como saída.
        assertThat(com(d -> ligacoes(d).add(no("{\"from\": \"n2:in\", \"to\": \"n3:open\"}"))))
                .extracting(Violation::code).containsExactly(BlueprintValidator.EDGE_PORT);
        assertThat(com(d -> ligacoes(d).add(no("{\"from\": \"n99:out\", \"to\": \"n3:open\"}"))))
                .extracting(Violation::code).containsExactly(BlueprintValidator.EDGE_NODE);
        assertThat(com(d -> ligacoes(d).add(no("{\"from\": \"n2\", \"to\": \"n3:open\"}"))))
                .extracting(Violation::code).containsExactly(BlueprintValidator.EDGE_FORMAT);
        assertThat(com(d -> nos(d).add(no("{\"id\": \"n1\", \"kind\": \"timer\", \"intervalSeconds\": 60, \"x\": 0, \"y\": 0}"))))
                .extracting(Violation::code).containsExactly(BlueprintValidator.DUPLICATE_NODE);
        assertThat(com(d -> ((ObjectNode) nos(d).get(3)).put("key", "inexistente")))
                .extracting(Violation::code).containsExactly(BlueprintValidator.VARIABLE);
        assertThat(com(d -> ((ObjectNode) nos(d).get(4)).put("intervalSeconds", 5)))
                .extracting(Violation::code).containsExactly(BlueprintValidator.TIMER_MINIMUM);
        assertThat(com(d -> ((ObjectNode) nos(d).get(7)).set("targets", JSON.createArrayNode())))
                .extracting(Violation::code).containsExactly(BlueprintValidator.NODE_CONFIG);
        assertThat(com(d -> ((ObjectNode) nos(d).get(1)).remove("expr")))
                .extracting(Violation::code).containsExactly(BlueprintValidator.NODE_CONFIG);
    }

    @Test
    void popupDeGrupoSoComPopupOnly() throws IOException {
        assertThat(com(d -> ((ObjectNode) nos(d).get(2)).set("target", no("{\"type\": \"group\", \"ref\": \"w1\"}"))))
                .extracting(Violation::code).containsExactly(BlueprintValidator.POPUP_GROUP);
    }

    @Test
    void slotForaDosDeclarados() throws IOException {
        Dashboard d = new DashboardFormat().read(exemplo().toString());
        BlueprintValidator.Contexto comSlots = new BlueprintValidator.Contexto(LimitesDeExpressao.PADRAO, 30,
                List.of("clientes.detalhe"), List.of("home.gestor"));
        assertThat(BlueprintValidator.validar(d, comSlots, false)).extracting(Violation::code)
                .containsExactly(BlueprintValidator.SLOT);
    }
}
