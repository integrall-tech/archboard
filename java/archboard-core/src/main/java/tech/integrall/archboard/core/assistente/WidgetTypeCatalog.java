package tech.integrall.archboard.core.assistente;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import tech.integrall.archboard.core.painel.Violation;
import tech.integrall.archboard.core.painel.ViolationCodes;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Catálogo de tipos de widget que o frontend manda ao criar a sessão (ADR-009, adendo de 03/12/2026, item 5).
 * Reflete o registro de widgets daquele designer, inclusive os do hospedeiro.
 *
 * <p>É dado vindo do navegador, logo não confiável: a forma é conferida, o tamanho é limitado e só ficam os tipos
 * ligados em {@code widgets.enabled-types}. Os limites protegem o servidor e o orçamento do modelo; não são
 * comportamento do tenant.
 */
public final class WidgetTypeCatalog {

    /** Tipos por catálogo. */
    public static final int MAX_TYPES = 200;
    /** Caracteres de {@code aiDescription}. */
    public static final int MAX_DESCRIPTION = 2000;
    /** Tamanho, em caracteres de JSON, de cada entrada (contrato de dados e formulário incluídos). */
    public static final int MAX_ENTRY_SIZE = 16_000;

    public static final String TOO_LARGE = "assistant.catalog.too-large";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final Map<String, WidgetType> types;

    private WidgetTypeCatalog(Map<String, WidgetType> types) {
        this.types = types;
    }

    /**
     * Um tipo de widget, como o agente o vê.
     *
     * @param entry a entrada inteira, já conferida, para {@code listWidgetTypes}
     */
    public record WidgetType(String type, int typeVersion, String category, String aiDescription, ObjectNode entry) {
        public WidgetType {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(entry, "entry");
        }
    }

    /** Erro na forma do catálogo; o endpoint responde 400 com as violações. */
    public static final class InvalidCatalogException extends RuntimeException {
        private final List<Violation> violations;

        public InvalidCatalogException(List<Violation> violations) {
            super("catálogo de widgets inválido: " + violations);
            this.violations = List.copyOf(violations);
        }

        public List<Violation> violations() {
            return violations;
        }
    }

    /**
     * Confere e filtra o catálogo.
     *
     * @param catalog      a lista vinda do frontend
     * @param enabledTypes {@code widgets.enabled-types} do tenant ({@code *} libera todos)
     * @throws InvalidCatalogException forma errada ou tamanho acima dos limites
     */
    public static WidgetTypeCatalog parse(JsonNode catalog, List<String> enabledTypes) {
        List<Violation> out = new ArrayList<>();
        if (catalog == null || !catalog.isArray()) {
            throw new InvalidCatalogException(List.of(Violation.of("$.widgetTypes", ViolationCodes.TYPE, "expected", "array")));
        }
        if (catalog.size() > MAX_TYPES) {
            throw new InvalidCatalogException(List.of(Violation.of("$.widgetTypes", TOO_LARGE, "limit", MAX_TYPES)));
        }
        boolean all = enabledTypes.contains("*");
        Map<String, WidgetType> types = new LinkedHashMap<>();
        for (int i = 0; i < catalog.size(); i++) {
            String path = "$.widgetTypes[" + i + "]";
            JsonNode e = catalog.get(i);
            if (!e.isObject()) {
                out.add(Violation.of(path, ViolationCodes.TYPE, "expected", "object"));
                continue;
            }
            if (JSON.writeValueAsString(e).length() > MAX_ENTRY_SIZE) {
                out.add(Violation.of(path, TOO_LARGE, "limit", MAX_ENTRY_SIZE));
                continue;
            }
            String type = text(e, "type", path, out);
            String category = text(e, "category", path, out);
            String description = text(e, "aiDescription", path, out);
            JsonNode version = e.get("typeVersion");
            if (version == null || !version.isInt() || version.asInt() < 1) {
                out.add(Violation.of(path + ".typeVersion", ViolationCodes.TYPE, "expected", "integer"));
            }
            if (description != null && description.length() > MAX_DESCRIPTION) {
                out.add(Violation.of(path + ".aiDescription", TOO_LARGE, "limit", MAX_DESCRIPTION));
            }
            for (String optional : List.of("dataContract", "configSchema", "defaultSize")) {
                JsonNode v = e.get(optional);
                if (v != null && !v.isObject() && !v.isNull()) {
                    out.add(Violation.of(path + "." + optional, ViolationCodes.TYPE, "expected", "object"));
                }
            }
            if (type == null || category == null || description == null || version == null || !version.isInt()) {
                continue;
            }
            if (types.containsKey(type)) {
                out.add(Violation.of(path + ".type", ViolationCodes.DUPLICATE, "value", type));
                continue;
            }
            if (!all && !enabledTypes.contains(type)) {
                continue;
            }
            // Só os campos conhecidos seguem para o modelo; o resto do que o navegador mandou fica de fora.
            ObjectNode entry = JSON.createObjectNode();
            entry.put("type", type);
            entry.put("typeVersion", version.asInt());
            entry.put("category", category);
            entry.put("aiDescription", description);
            for (String optional : List.of("dataContract", "configSchema", "defaultSize")) {
                JsonNode v = e.get(optional);
                if (v != null && v.isObject()) {
                    entry.set(optional, v.deepCopy());
                }
            }
            types.put(type, new WidgetType(type, version.asInt(), category, description, entry));
        }
        if (!out.isEmpty()) {
            throw new InvalidCatalogException(out);
        }
        return new WidgetTypeCatalog(types);
    }

    public boolean contains(String type) {
        return types.containsKey(type);
    }

    public Map<String, WidgetType> types() {
        return Map.copyOf(types);
    }

    /** O catálogo para {@code listWidgetTypes}. */
    public ArrayNode toJson() {
        ArrayNode out = JSON.createArrayNode();
        types.values().forEach(t -> out.add(t.entry().deepCopy()));
        return out;
    }

    private static String text(JsonNode e, String field, String path, List<Violation> out) {
        JsonNode v = e.get(field);
        if (v == null || v.isNull()) {
            out.add(Violation.of(path + "." + field, ViolationCodes.REQUIRED));
            return null;
        }
        if (!v.isString() || v.asString().isBlank()) {
            out.add(Violation.of(path + "." + field, ViolationCodes.TYPE, "expected", "string"));
            return null;
        }
        return v.asString();
    }
}
