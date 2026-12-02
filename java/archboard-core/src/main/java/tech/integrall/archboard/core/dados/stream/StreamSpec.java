package tech.integrall.archboard.core.dados.stream;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinition;
import tech.integrall.archboard.core.dados.http.JsonPathLite;
import tools.jackson.databind.JsonNode;

/**
 * Definição de um dataset {@code stream} já lida (RFC-002, seção 3.2). A gravação já validou tudo.
 *
 * @param topic           tópico MQTT, ou {@code null}
 * @param path            caminho WebSocket, ou {@code null}
 * @param append          modo {@code append}; senão, {@code replace}
 * @param window          janela do {@code append} (1 no {@code replace})
 * @param tenantField     campo da mensagem com o tenant, ou {@code null} (dataset global)
 * @param attributeFields campo da mensagem de cada atributo de escopo
 * @param fields          campo de saída para o caminho na mensagem; vazio usa as chaves da mensagem
 */
public record StreamSpec(String topic, String path, boolean append, int window, JsonPathLite tenantField,
                         Map<String, JsonPathLite> attributeFields, Map<String, JsonPathLite> fields) {

    public static StreamSpec of(DatasetDefinition def) {
        JsonNode d = def.definition();
        boolean append = "append".equals(d.path("mode").asString("replace"));
        return new StreamSpec(
                d.path("topic").isString() ? d.path("topic").asString() : null,
                d.path("path").isString() ? d.path("path").asString() : null,
                append,
                append ? d.path("window").asInt(1) : 1,
                d.path("tenantField").isString() ? JsonPathLite.parse(d.path("tenantField").asString()).orElseThrow() : null,
                caminhos(d.get("attributeFields")),
                caminhos(d.get("fields")));
    }

    private static Map<String, JsonPathLite> caminhos(JsonNode node) {
        Map<String, JsonPathLite> out = new LinkedHashMap<>();
        if (node != null && node.isObject()) {
            node.properties().forEach(e -> out.put(e.getKey(), JsonPathLite.parse(e.getValue().asString()).orElseThrow()));
        }
        return Map.copyOf(out);
    }

    /** Valor de texto de um campo da mensagem, para comparar com o escopo. */
    static Optional<String> texto(JsonPathLite p, JsonNode msg) {
        return p.first(msg).filter(n -> !n.isNull() && (n.isValueNode())).map(n -> n.isString() ? n.asString() : n.toString());
    }
}
