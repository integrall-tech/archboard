package tech.integrall.archboard.core.assistente;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;

/**
 * Definição das ferramentas do agente para o modelo: nome, descrição e esquema dos argumentos (JSON Schema). É o
 * contrato estável do ADR-009: toda implementação de {@link DesignAssistant} oferece ao modelo estas ferramentas.
 */
public final class AssistantToolSpecs {

    private static final ArrayNode DEFINITIONS = load();

    private AssistantToolSpecs() {
    }

    /** Cópia das definições, na ordem em que o modelo as recebe. */
    public static ArrayNode definitions() {
        return DEFINITIONS.deepCopy();
    }

    private static ArrayNode load() {
        try (InputStream in = AssistantToolSpecs.class.getResourceAsStream("ferramentas.json")) {
            if (in == null) {
                throw new IllegalStateException("ferramentas.json ausente");
            }
            return (ArrayNode) JsonMapper.builder().build().readTree(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
