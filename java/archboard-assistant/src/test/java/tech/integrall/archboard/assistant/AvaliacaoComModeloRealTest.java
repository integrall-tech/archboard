package tech.integrall.archboard.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * Avaliação dos pedidos de referência com o modelo real (add-design-assistant, 5.1; ADR-009, adendo, item 10): só
 * localmente, com a chave no ambiente. Fora do CI: a tag fica excluída por padrão, e sem {@code OPENROUTER_API_KEY} o
 * teste nem roda. Para rodar:
 *
 * <pre>
 * OPENROUTER_API_KEY=... mvn -pl archboard-assistant -am test -Pavaliacao-ia
 * </pre>
 *
 * {@code OPENROUTER_MODEL} escolhe o modelo (padrão: {@code anthropic/claude-haiku-5.5}); {@code OPENROUTER_BASE_URL},
 * o endereço (padrão: o do OpenRouter).
 */
@Tag("avaliacao-ia")
@EnabledIfEnvironmentVariable(named = "OPENROUTER_API_KEY", matches = ".+")
class AvaliacaoComModeloRealTest {

    @Test
    void pedidosDeReferenciaComOModeloReal() {
        String chave = System.getenv("OPENROUTER_API_KEY");
        String modelo = System.getenv().getOrDefault("OPENROUTER_MODEL", "anthropic/claude-haiku-5.5");
        String url = System.getenv().getOrDefault("OPENROUTER_BASE_URL", "https://openrouter.ai/api/v1");
        ModelProvider provedor = new OpenAiCompatibleProvider(url, chave);
        List<AvaliacaoDePedidos.Resultado> resultados = new ArrayList<>();
        for (AvaliacaoDePedidos.Caso caso : AvaliacaoDePedidos.casos()) {
            // A recusa antes do rascunho é do roteiro; com o modelo real, vale só o resultado.
            tools.jackson.databind.node.ObjectNode esperado = (tools.jackson.databind.node.ObjectNode) caso.esperado().deepCopy();
            esperado.remove("recusaAntes");
            AvaliacaoDePedidos.Caso semRoteiro = new AvaliacaoDePedidos.Caso(caso.nome(), caso.pedido(), esperado, caso.roteiro());
            resultados.add(AvaliacaoDePedidos.avaliar(semRoteiro, provedor, modelo));
        }
        StringBuilder relatorio = new StringBuilder("\nAvaliação com " + modelo + "\n");
        int passou = 0;
        for (AvaliacaoDePedidos.Resultado r : resultados) {
            passou += r.passou() ? 1 : 0;
            relatorio.append(r.passou() ? "  ok    " : "  FALHA ").append(r.caso().nome())
                    .append(" · ").append(r.tokens()).append(" tokens, ").append(r.chamadas()).append(" ferramentas\n");
            r.falhas().forEach(f -> relatorio.append("        ").append(f).append('\n'));
        }
        relatorio.append(passou).append(" de ").append(resultados.size()).append(" casos\n");
        System.out.println(relatorio);
        assertThat(passou).as(relatorio.toString()).isEqualTo(resultados.size());
    }
}
