package tech.integrall.archboard.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Pedidos de referência no CI (add-design-assistant, 5.1 e 5.2), com o modelo simulado: o roteiro de cada caso passa
 * pelo laço, pelas ferramentas e pela validação reais, sem chave nem custo. Um dos casos propõe primeiro um patch
 * inválido, que o núcleo recusa e devolve ao agente, e depois o corrige.
 */
class PedidosDeReferenciaTest {

    static java.util.List<AvaliacaoDePedidos.Caso> casos() {
        return AvaliacaoDePedidos.casos();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("casos")
    void casoDeReferencia(AvaliacaoDePedidos.Caso caso) {
        AvaliacaoDePedidos.Resultado r = AvaliacaoDePedidos.avaliar(caso, AvaliacaoDePedidos.simulado(caso), "modelo-simulado");
        assertThat(r.falhas()).as(caso.nome()).isEmpty();
    }

    /** O avaliador acusa: sem rascunho mostrado, ou com o widget errado, o caso falha. */
    @org.junit.jupiter.api.Test
    void avaliadorAcusaResultadoErrado() {
        AvaliacaoDePedidos.Caso medidor = AvaliacaoDePedidos.casos().get(0);
        AvaliacaoDePedidos.Caso semMostrar = new AvaliacaoDePedidos.Caso(medidor.nome(), medidor.pedido(), medidor.esperado(),
                AvaliacaoDePedidos.JSON.readTree("[{\"texto\": \"Não fiz nada.\"}]"));
        assertThat(AvaliacaoDePedidos.avaliar(semMostrar, AvaliacaoDePedidos.simulado(semMostrar), "m").falhas())
                .containsExactly("nenhum rascunho mostrado ao autor");
        AvaliacaoDePedidos.Caso linha = AvaliacaoDePedidos.casos().get(2);
        AvaliacaoDePedidos.Caso trocado = new AvaliacaoDePedidos.Caso(linha.nome(), linha.pedido(), medidor.esperado(), linha.roteiro());
        assertThat(AvaliacaoDePedidos.avaliar(trocado, AvaliacaoDePedidos.simulado(trocado), "m").falhas())
                .singleElement().asString().startsWith("esperava widget novo gauge");
    }
}

