package tech.integrall.archboard.core.assistente;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import tech.integrall.archboard.core.painel.Violation;
import tech.integrall.archboard.core.painel.ViolationCodes;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Aplicador puro de patch: painel + patch → painel (RFC-004, seção 2.2). Não muda o painel recebido e não sabe
 * de catálogo, datasets nem tenant: confere só a forma de cada operação, os caminhos de {@code updateWidget} e os
 * ids. O resto é com {@link PatchValidator}.
 *
 * <p>Widget novo usa id provisório ({@code novo-1}, {@code novo-2}…), e o painel resultante mantém esses ids; ao
 * aceitar, o designer troca pelos definitivos (ADR-009, adendo de 03/12/2026, item 1). Operação com erro é pulada,
 * para as violações das outras também aparecerem.
 */
public final class PatchApplier {

    public static final String ADD_WIDGET = "addWidget";
    public static final String UPDATE_WIDGET = "updateWidget";
    public static final String MOVE_WIDGET = "moveWidget";
    public static final String REMOVE_WIDGET = "removeWidget";
    public static final String ADD_VARIABLE = "addVariable";
    public static final String ADD_FILTER = "addFilter";
    public static final String SET_THEME = "setTheme";
    public static final String SET_LAYOUT = "setLayout";

    /** Operações aceitas. {@code setBlueprint} fica de fora nesta versão: o grafo de interações é do autor. */
    public static final Set<String> OPERATIONS = Set.of(ADD_WIDGET, UPDATE_WIDGET, MOVE_WIDGET, REMOVE_WIDGET,
            ADD_VARIABLE, ADD_FILTER, SET_THEME, SET_LAYOUT);

    /** Raízes que {@code updateWidget.set} pode alterar. */
    public static final List<String> ALLOWED_ROOTS = List.of("props", "data", "style", "placement");

    /** Id provisório de widget novo. */
    public static final Pattern PROVISIONAL_ID = Pattern.compile("novo-[1-9][0-9]*");

    private PatchApplier() {
    }

    /**
     * @param dashboard painel resultante, com os ids provisórios
     * @param touched   widgets criados ou alterados pelo patch, com o índice da última operação que mexeu em cada um
     */
    public record Result(ObjectNode dashboard, List<Violation> violations, Map<String, Integer> touched) {
        public Result {
            violations = List.copyOf(violations);
            touched = Map.copyOf(touched);
        }

        public boolean valid() {
            return violations.isEmpty();
        }
    }

    public static Result apply(JsonNode dashboard, JsonNode patch) {
        if (!(dashboard instanceof ObjectNode source)) {
            throw new IllegalArgumentException("o painel precisa ser um objeto JSON");
        }
        ObjectNode doc = source.deepCopy();
        List<Violation> out = new ArrayList<>();
        Map<String, Integer> touched = new LinkedHashMap<>();
        if (patch == null || !patch.isObject()) {
            out.add(Violation.of("$", PatchCodes.SCHEMA, "expected", "object"));
            return new Result(doc, out, touched);
        }
        JsonNode summary = patch.get("summary");
        if (summary == null || !summary.isString() || summary.asString().isBlank()) {
            out.add(Violation.of("$.summary", PatchCodes.SCHEMA, "rule", ViolationCodes.REQUIRED));
        }
        JsonNode ops = patch.get("ops");
        if (ops == null || !ops.isArray() || ops.isEmpty()) {
            out.add(Violation.of("$.ops", PatchCodes.SCHEMA, "rule", ViolationCodes.REQUIRED));
            return new Result(doc, out, touched);
        }
        Set<String> ids = widgetIds(doc);
        for (int i = 0; i < ops.size(); i++) {
            String path = "$.ops[" + i + "]";
            JsonNode op = ops.get(i);
            JsonNode name = op.isObject() ? op.get("op") : null;
            if (name == null || !name.isString() || !OPERATIONS.contains(name.asString())) {
                out.add(new Violation(path + ".op", PatchCodes.SCHEMA,
                        Map.of("rule", ViolationCodes.ENUM, "value", name == null ? "" : name.asString(""), "allowed", List.copyOf(OPERATIONS))));
                continue;
            }
            switch (name.asString()) {
                case ADD_WIDGET -> addWidget(doc, (ObjectNode) op, path, ids, touched, i, out);
                case UPDATE_WIDGET -> updateWidget(doc, op, path, ids, touched, i, out);
                case MOVE_WIDGET -> moveWidget(doc, op, path, ids, touched, i, out);
                case REMOVE_WIDGET -> removeWidget(doc, op, path, ids, touched, out);
                case ADD_VARIABLE -> append(doc, "variables", object(op, "variable", path, out));
                case ADD_FILTER -> append(doc, "filters", object(op, "filter", path, out));
                case SET_THEME -> merge(doc, "theme", object(op, "theme", path, out));
                case SET_LAYOUT -> merge(doc, "layout", object(op, "layout", path, out));
                default -> throw new IllegalStateException(name.asString());
            }
        }
        return new Result(doc, out, touched);
    }

    // ---------------------------------------------------------------------------------------------------------

    private static void addWidget(ObjectNode doc, ObjectNode op, String path, Set<String> ids, Map<String, Integer> touched,
                                  int index, List<Violation> out) {
        ObjectNode widget = object(op, "widget", path, out);
        if (widget == null) {
            return;
        }
        JsonNode id = widget.get("id");
        String value;
        if (id == null || id.isNull()) {
            value = nextProvisional(ids);
            widget.put("id", value);
        } else if (!id.isString() || !PROVISIONAL_ID.matcher(id.asString()).matches()) {
            out.add(new Violation(path + ".widget.id", PatchCodes.SCHEMA,
                    Map.of("rule", "provisional-id", "value", id.asString(""), "pattern", PROVISIONAL_ID.pattern())));
            return;
        } else {
            value = id.asString();
        }
        widgets(doc).add(widget);
        ids.add(value);
        touched.put(value, index);
    }

    private static void updateWidget(ObjectNode doc, JsonNode op, String path, Set<String> ids, Map<String, Integer> touched,
                                     int index, List<Violation> out) {
        ObjectNode widget = existing(doc, op, path, ids, out);
        ObjectNode set = object(op, "set", path, out);
        if (widget == null || set == null) {
            return;
        }
        if (set.isEmpty()) {
            out.add(Violation.of(path + ".set", PatchCodes.SCHEMA, "rule", ViolationCodes.REQUIRED));
            return;
        }
        List<Violation> local = new ArrayList<>();
        set.properties().forEach(e -> {
            String[] parts = e.getKey().split("\\.", -1);
            boolean allowed = parts.length >= 2 && ALLOWED_ROOTS.contains(parts[0]);
            for (String p : parts) {
                allowed &= !p.isEmpty() && !p.startsWith("__");
            }
            if (!allowed) {
                local.add(new Violation(path + ".set." + e.getKey(), PatchCodes.PATH_NOT_ALLOWED,
                        Map.of("path", e.getKey(), "allowed", ALLOWED_ROOTS)));
            }
        });
        if (!local.isEmpty()) {
            out.addAll(local);
            return;
        }
        ObjectNode target = widget.deepCopy();
        for (var e : set.properties()) {
            String[] parts = e.getKey().split("\\.");
            ObjectNode node = target;
            boolean ok = true;
            for (int k = 0; k < parts.length - 1 && ok; k++) {
                JsonNode next = node.get(parts[k]);
                if (next == null || next.isNull()) {
                    node = node.putObject(parts[k]);
                } else if (next.isObject()) {
                    node = (ObjectNode) next;
                } else {
                    out.add(new Violation(path + ".set." + e.getKey(), PatchCodes.SCHEMA,
                            Map.of("rule", ViolationCodes.TYPE, "expected", "object", "at", parts[k])));
                    ok = false;
                }
            }
            if (!ok) {
                return;
            }
            String leaf = parts[parts.length - 1];
            if (e.getValue().isNull()) {
                node.remove(leaf);
            } else {
                node.set(leaf, e.getValue().deepCopy());
            }
        }
        widget.removeAll();
        widget.setAll(target);
        touched.put(widget.get("id").asString(), index);
    }

    private static void moveWidget(ObjectNode doc, JsonNode op, String path, Set<String> ids, Map<String, Integer> touched,
                                   int index, List<Violation> out) {
        ObjectNode widget = existing(doc, op, path, ids, out);
        ObjectNode placement = object(op, "placement", path, out);
        if (widget == null || placement == null) {
            return;
        }
        widget.set("placement", placement);
        touched.put(widget.get("id").asString(), index);
    }

    private static void removeWidget(ObjectNode doc, JsonNode op, String path, Set<String> ids, Map<String, Integer> touched,
                                     List<Violation> out) {
        ObjectNode widget = existing(doc, op, path, ids, out);
        if (widget == null) {
            return;
        }
        // O widget sai com os filhos (estrutura, ADR-022), e as referências em filtros acompanham.
        Set<String> gone = new HashSet<>();
        gone.add(widget.get("id").asString());
        boolean grew = true;
        ArrayNode list = widgets(doc);
        while (grew) {
            grew = false;
            for (JsonNode w : list) {
                String parent = w.path("parent").path("id").asString(null);
                if (parent != null && gone.contains(parent) && gone.add(w.path("id").asString())) {
                    grew = true;
                }
            }
        }
        for (int k = list.size() - 1; k >= 0; k--) {
            if (gone.contains(list.get(k).path("id").asString())) {
                list.remove(k);
            }
        }
        if (doc.get("filters") instanceof ArrayNode filters) {
            for (JsonNode f : filters) {
                if (f.get("targets") instanceof ArrayNode targets) {
                    for (int k = targets.size() - 1; k >= 0; k--) {
                        if (gone.contains(targets.get(k).asString(""))) {
                            targets.remove(k);
                        }
                    }
                }
            }
        }
        ids.removeAll(gone);
        gone.forEach(touched::remove);
    }

    private static ObjectNode existing(ObjectNode doc, JsonNode op, String path, Set<String> ids, List<Violation> out) {
        JsonNode id = op.get("id");
        if (id == null || !id.isString()) {
            out.add(Violation.of(path + ".id", PatchCodes.SCHEMA, "rule", ViolationCodes.REQUIRED));
            return null;
        }
        if (ids.contains(id.asString())) {
            for (JsonNode w : widgets(doc)) {
                if (id.asString().equals(w.path("id").asString(null))) {
                    return (ObjectNode) w;
                }
            }
        }
        out.add(Violation.of(path + ".id", PatchCodes.WIDGET_NOT_FOUND, "widget", id.asString()));
        return null;
    }

    private static ObjectNode object(JsonNode op, String field, String path, List<Violation> out) {
        JsonNode v = op.get(field);
        if (v == null || !v.isObject()) {
            out.add(new Violation(path + "." + field, PatchCodes.SCHEMA, Map.of("rule", ViolationCodes.REQUIRED, "expected", "object")));
            return null;
        }
        return ((ObjectNode) v).deepCopy();
    }

    private static void append(ObjectNode doc, String field, ObjectNode item) {
        if (item == null) {
            return;
        }
        JsonNode list = doc.get(field);
        (list instanceof ArrayNode a ? a : doc.putArray(field)).add(item);
    }

    private static void merge(ObjectNode doc, String field, ObjectNode values) {
        if (values == null) {
            return;
        }
        JsonNode current = doc.get(field);
        (current instanceof ObjectNode o ? o : doc.putObject(field)).setAll(values);
    }

    private static ArrayNode widgets(ObjectNode doc) {
        JsonNode list = doc.get("widgets");
        return list instanceof ArrayNode a ? a : doc.putArray("widgets");
    }

    private static Set<String> widgetIds(ObjectNode doc) {
        Set<String> ids = new HashSet<>();
        for (JsonNode w : widgets(doc)) {
            String id = w.path("id").asString(null);
            if (id != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    private static String nextProvisional(Set<String> ids) {
        int n = 1;
        while (ids.contains("novo-" + n)) {
            n++;
        }
        return "novo-" + n;
    }
}
