package tech.integrall.archboard.assistant;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import tech.integrall.archboard.core.assistente.DesignAssistant;
import tech.integrall.archboard.core.contrato.DesignAssistantContract;
import tools.jackson.databind.JsonNode;

/** A implementação padrão passa na suíte de contrato (add-design-assistant, 3.2), com o modelo simulado no lugar do provedor. */
class DefaultDesignAssistantContractTest extends DesignAssistantContract {

    @Override
    protected DesignAssistant assistantWith(SimulatedModel model) {
        AtomicInteger ids = new AtomicInteger();
        ModelProvider simulado = (request, text, cancelled) -> {
            // Resultados das ferramentas do turno anterior: as mensagens "tool" depois da última do assistente.
            List<JsonNode> results = new ArrayList<>();
            List<ModelProvider.Message> msgs = request.messages();
            for (int i = msgs.size() - 1; i >= 0 && msgs.get(i).role().equals("tool"); i--) {
                results.add(0, JSON.readTree(msgs.get(i).content()));
            }
            SimulatedTurn turn = model.next(results);
            if (!turn.text().isEmpty()) {
                text.accept(turn.text());
            }
            List<ModelProvider.ToolCall> calls = turn.calls().stream()
                    .map(c -> new ModelProvider.ToolCall("c" + ids.incrementAndGet(), c.name(), JSON.writeValueAsString(c.arguments())))
                    .toList();
            return new ModelProvider.Turn(turn.text(), calls, turn.tokens(), calls.isEmpty() ? "stop" : "tool_calls");
        };
        return new DefaultDesignAssistant(simulado);
    }
}
