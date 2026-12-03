package tech.integrall.archboard.core.assistente;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tech.integrall.archboard.core.painel.DashboardValidationException;
import tech.integrall.archboard.core.painel.Violation;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Validação de patch pelo núcleo, antes de o designer mostrar o rascunho (spec design-assistant, "Patch validado
 * pelo núcleo"; RFC-004, seção 2.2):
 * <ol>
 *   <li>forma do patch, caminhos de {@code updateWidget} e ids ({@link PatchApplier});</li>
 *   <li>o painel resultante no esquema e nas regras estruturais do painel ({@link DashboardFormat});</li>
 *   <li>tipo de cada widget criado ou alterado no catálogo da sessão;</li>
 *   <li>dataset de cada widget criado ou alterado entre os visíveis ao usuário;</li>
 *   <li>no layout em grade, nenhum widget criado ou alterado sobreposto a outro.</li>
 * </ol>
 * As violações voltam ao agente como resultado de {@code proposePatch}.
 */
public final class PatchValidator {

    /** Breakpoints da grade (ADR-004). */
    private static final List<String> BREAKPOINTS = List.of("lg", "md", "sm", "xs");

    private final DashboardFormat format;

    public PatchValidator(DashboardFormat format) {
        this.format = Objects.requireNonNull(format, "format");
    }

    /**
     * @param widgetTypes     catálogo da sessão, já filtrado por {@code widgets.enabled-types}
     * @param visibleDatasets chaves dos datasets que o usuário pode usar
     */
    public record Context(WidgetTypeCatalog widgetTypes, Set<String> visibleDatasets) {
        public Context {
            Objects.requireNonNull(widgetTypes, "widgetTypes");
            visibleDatasets = Set.copyOf(visibleDatasets);
        }
    }

    /** @param dashboard o painel com o patch aplicado (ids provisórios), só confiável quando {@link #valid()} */
    public record Result(ObjectNode dashboard, List<Violation> violations) {
        public Result {
            violations = List.copyOf(violations);
        }

        public boolean valid() {
            return violations.isEmpty();
        }
    }

    public Result validate(JsonNode dashboard, JsonNode patch, Context ctx) {
        PatchApplier.Result applied = PatchApplier.apply(dashboard, patch);
        if (!applied.valid()) {
            return new Result(applied.dashboard(), applied.violations());
        }
        List<Violation> out = new ArrayList<>();
        try {
            format.read(applied.dashboard());
        } catch (DashboardValidationException e) {
            for (Violation v : e.violations()) {
                Map<String, Object> params = new LinkedHashMap<>(v.params());
                params.put("rule", v.code());
                out.add(new Violation(v.path(), PatchCodes.SCHEMA, params));
            }
            return new Result(applied.dashboard(), out);
        }
        Map<String, JsonNode> byId = new HashMap<>();
        for (JsonNode w : applied.dashboard().path("widgets")) {
            byId.put(w.path("id").asString(), w);
        }
        applied.touched().forEach((id, index) -> {
            JsonNode w = byId.get(id);
            String path = "$.ops[" + index + "]";
            String type = w.path("type").asString("");
            if (!ctx.widgetTypes().contains(type)) {
                out.add(new Violation(path, PatchCodes.WIDGET_TYPE, Map.of("widget", id, "type", type)));
            }
            String dataset = w.path("data").path("dataset").asString(null);
            if (dataset != null && !ctx.visibleDatasets().contains(dataset)) {
                out.add(new Violation(path, PatchCodes.DATASET, Map.of("widget", id, "dataset", dataset)));
            }
        });
        if ("grid".equals(applied.dashboard().path("layout").path("mode").asString(""))) {
            overlaps(applied.dashboard(), applied.touched(), out);
        }
        return new Result(applied.dashboard(), out);
    }

    /** Pares sobrepostos, no mesmo pai e no mesmo breakpoint, em que ao menos um widget foi mexido pelo patch. */
    private static void overlaps(ObjectNode doc, Map<String, Integer> touched, List<Violation> out) {
        List<JsonNode> widgets = new ArrayList<>();
        for (JsonNode w : doc.path("widgets")) {
            // Grupo só de popup não aparece no layout (RFC-004, seção 1.3).
            if (!w.path("popupOnly").asBoolean(false)) {
                widgets.add(w);
            }
        }
        Set<String> reported = new HashSet<>();
        for (JsonNode a : widgets) {
            String idA = a.path("id").asString();
            Integer index = touched.get(idA);
            if (index == null) {
                continue;
            }
            for (JsonNode b : widgets) {
                String idB = b.path("id").asString();
                if (idA.equals(idB) || !sameParent(a, b)) {
                    continue;
                }
                for (String bp : BREAKPOINTS) {
                    JsonNode ca = a.path("placement").path(bp);
                    JsonNode cb = b.path("placement").path(bp);
                    if (ca.isObject() && cb.isObject() && intersect(ca, cb)) {
                        String pair = idA.compareTo(idB) < 0 ? idA + "|" + idB + "|" + bp : idB + "|" + idA + "|" + bp;
                        if (reported.add(pair)) {
                            out.add(new Violation("$.ops[" + index + "]", PatchCodes.OVERLAP,
                                    Map.of("widget", idA, "other", idB, "breakpoint", bp)));
                        }
                    }
                }
            }
        }
    }

    private static boolean sameParent(JsonNode a, JsonNode b) {
        return a.path("parent").path("id").asString("").equals(b.path("parent").path("id").asString(""))
                && a.path("parent").path("slot").asString("").equals(b.path("parent").path("slot").asString(""));
    }

    private static boolean intersect(JsonNode a, JsonNode b) {
        int ax = a.path("x").asInt(), ay = a.path("y").asInt(), aw = a.path("w").asInt(), ah = a.path("h").asInt();
        int bx = b.path("x").asInt(), by = b.path("y").asInt(), bw = b.path("w").asInt(), bh = b.path("h").asInt();
        return ax < bx + bw && bx < ax + aw && ay < by + bh && by < ay + ah;
    }
}
