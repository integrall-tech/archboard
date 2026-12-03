package tech.integrall.archboard.core.painel;

import static tech.integrall.archboard.core.painel.JsonPath.field;
import static tech.integrall.archboard.core.painel.JsonPath.index;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tech.integrall.archboard.core.painel.modelo.Blueprint;
import tech.integrall.archboard.core.painel.modelo.Breakpoints;
import tech.integrall.archboard.core.painel.modelo.Dashboard;
import tech.integrall.archboard.core.painel.modelo.Filter;
import tech.integrall.archboard.core.painel.modelo.GridCell;
import tech.integrall.archboard.core.painel.modelo.Layout;

import tech.integrall.archboard.core.painel.modelo.Placement;
import tech.integrall.archboard.core.painel.modelo.Refresh;
import tech.integrall.archboard.core.painel.modelo.Theme;
import tech.integrall.archboard.core.painel.modelo.Variable;
import tech.integrall.archboard.core.painel.modelo.Widget;
import tech.integrall.archboard.core.painel.modelo.WidgetData;
import tech.integrall.archboard.core.painel.modelo.WidgetParent;
import tech.integrall.archboard.core.painel.modelo.WidgetStyle;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.exc.InvalidNullException;
import tools.jackson.databind.exc.ValueInstantiationException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.type.LogicalType;

/**
 * Validador do painel pelo modelo tipado gerado do esquema, sem validador genérico de JSON Schema
 * (ADR-016).
 *
 * <p>Duas fases:
 * <ol>
 *   <li><b>estrutural</b>: equivale ao JSON Schema canônico. O binding estrito para o modelo gerado
 *       acusa tipo, enumeração e {@code null} indevido; as regras explícitas acusam obrigatório,
 *       tamanho, mínimo, valor fixo e as regras que dependem do modo de layout. O teste de
 *       concordância prova, com o networknt, que esta fase e o esquema dão o mesmo veredito;</li>
 *   <li><b>semântica</b>: regras do núcleo que o esquema não expressa, como identificadores únicos.</li>
 * </ol>
 *
 * <p>O binding para no primeiro erro de tipo; as regras explícitas acumulam todas as violações.
 */
public final class DashboardValidator {

    /** Mapeador estrito: sem coerção de tipos e sem aceitar {@code null} onde o esquema pede um tipo. */
    static final JsonMapper STRICT_MAPPER = JsonMapper.builder()
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .withCoercionConfigDefaults(config -> config
                    .setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.EmptyArray, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.EmptyObject, CoercionAction.Fail))
            .withCoercionConfig(LogicalType.Textual, config -> config
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
            .changeDefaultNullHandling(ignored -> JsonSetter.Value.forValueNulls(Nulls.FAIL))
            // Campos sem tipo no esquema ("default", "background") aceitam null.
            .withConfigOverride(Object.class, override -> override
                    .setNullHandling(JsonSetter.Value.forValueNulls(Nulls.SET)))
            .build();

    private final int currentVersion;

    public DashboardValidator(int currentVersion) {
        this.currentVersion = currentVersion;
    }

    /** Resultado da validação: o modelo, quando o binding deu certo, e as violações. */
    public record Result(Dashboard dashboard, List<Violation> violations) {

        public boolean valid() {
            return violations.isEmpty();
        }
    }

    /** As duas fases. */
    public Result validate(JsonNode document) {
        Result structural = validateStructure(document);
        if (!structural.valid()) {
            return structural;
        }
        List<Violation> violations = new ArrayList<>();
        semanticRules(structural.dashboard(), violations);
        return new Result(structural.dashboard(), List.copyOf(violations));
    }

    /** Só a fase estrutural, equivalente ao JSON Schema. Usada pelo teste de concordância. */
    public Result validateStructure(JsonNode document) {
        if (document == null || !document.isObject()) {
            return new Result(null, List.of(Violation.of(JsonPath.ROOT, ViolationCodes.TYPE, "expected", "object")));
        }
        Dashboard dashboard;
        try {
            dashboard = STRICT_MAPPER.treeToValue(document, Dashboard.class);
        } catch (DatabindException e) {
            return new Result(null, List.of(fromBindingError(e)));
        }
        List<Violation> violations = new ArrayList<>();
        structuralRules(dashboard, violations);
        return new Result(dashboard, List.copyOf(violations));
    }

    // ---------------------------------------------------------------------------------------------
    // Erros de binding

    private static Violation fromBindingError(DatabindException e) {
        StringBuilder path = new StringBuilder(JsonPath.ROOT);
        for (JacksonException.Reference ref : e.getPath()) {
            if (ref.getPropertyName() != null) {
                path.append('.').append(ref.getPropertyName());
            } else if (ref.getIndex() >= 0) {
                path.append('[').append(ref.getIndex()).append(']');
            }
        }
        boolean enumFailure = e instanceof ValueInstantiationException
                || (e instanceof InvalidFormatException f && f.getTargetType() != null && f.getTargetType().isEnum());
        if (enumFailure) {
            return Violation.of(path.toString(), ViolationCodes.ENUM);
        }
        if (e instanceof InvalidNullException) {
            return Violation.of(path.toString(), ViolationCodes.TYPE, "actual", "null");
        }
        return Violation.of(path.toString(), ViolationCodes.TYPE);
    }

    // ---------------------------------------------------------------------------------------------
    // Fase estrutural: regras do esquema que o binding não cobre

    private void structuralRules(Dashboard d, List<Violation> out) {
        String root = JsonPath.ROOT;
        if (required(d.getSchemaVersion(), field(root, "schemaVersion"), out)
                && d.getSchemaVersion() != currentVersion) {
            out.add(Violation.of(field(root, "schemaVersion"), ViolationCodes.CONST, "expected", currentVersion));
        }
        minLength(d.getId(), field(root, "id"), out);
        if (required(d.getName(), field(root, "name"), out)) {
            minLength(d.getName(), field(root, "name"), out);
        }

        Layout.Mode mode = null;
        String layoutPath = field(root, "layout");
        if (required(d.getLayout(), layoutPath, out)) {
            mode = layout(d.getLayout(), layoutPath, out);
        }
        if (d.getTheme() != null) {
            theme(d.getTheme(), field(root, "theme"), out);
        }
        if (d.getRefresh() != null) {
            refresh(d.getRefresh(), field(root, "refresh"), out);
        }
        items(d.getVariables(), field(root, "variables"), out, this::variable);
        items(d.getFilters(), field(root, "filters"), out, this::filter);

        String widgetsPath = field(root, "widgets");
        if (required(d.getWidgets(), widgetsPath, out)) {
            Layout.Mode resolved = mode;
            items(d.getWidgets(), widgetsPath, out, (w, p, o) -> widget(w, p, resolved, o));
        }
        if (d.getBlueprint() != null) {
            blueprint(d.getBlueprint(), field(root, "blueprint"), out);
        }
    }

    private Layout.Mode layout(Layout l, String path, List<Violation> out) {
        Layout.Mode mode = l.getMode();
        required(mode, field(path, "mode"), out);
        minimum(l.getColumns(), 1, field(path, "columns"), out);
        minimum(l.getRowHeight(), 1, field(path, "rowHeight"), out);
        minimum(l.getGap(), 0, field(path, "gap"), out);
        if (l.getBreakpoints() != null) {
            breakpoints(l.getBreakpoints(), field(path, "breakpoints"), out);
        }
        minimum(l.getWidth(), 1, field(path, "width"), out);
        minimum(l.getHeight(), 1, field(path, "height"), out);
        // fit (contain, cover, stretch) é enumeração do esquema: valor desconhecido é recusado na leitura, como o mode.
        if (mode == Layout.Mode.GRID) {
            required(l.getColumns(), field(path, "columns"), out);
            required(l.getRowHeight(), field(path, "rowHeight"), out);
            required(l.getGap(), field(path, "gap"), out);
            required(l.getBreakpoints(), field(path, "breakpoints"), out);
        } else if (mode == Layout.Mode.CANVAS) {
            required(l.getWidth(), field(path, "width"), out);
            required(l.getHeight(), field(path, "height"), out);
        }
        return mode;
    }

    private void breakpoints(Breakpoints b, String path, List<Violation> out) {
        minimum(b.getLg(), 0, field(path, "lg"), out);
        minimum(b.getMd(), 0, field(path, "md"), out);
        minimum(b.getSm(), 0, field(path, "sm"), out);
        minimum(b.getXs(), 0, field(path, "xs"), out);
    }

    private void theme(Theme t, String path, List<Violation> out) {
        minLength(t.getPalette(), field(path, "palette"), out);
    }

    private void refresh(Refresh r, String path, List<Violation> out) {
        minimum(r.getIntervalSeconds(), 1, field(path, "intervalSeconds"), out);
    }

    private void variable(Variable v, String path, List<Violation> out) {
        if (required(v.getKey(), field(path, "key"), out)) {
            minLength(v.getKey(), field(path, "key"), out);
        }
        if (required(v.getType(), field(path, "type"), out)) {
            minLength(v.getType(), field(path, "type"), out);
        }
    }

    private void filter(Filter f, String path, List<Violation> out) {
        if (required(f.getId(), field(path, "id"), out)) {
            minLength(f.getId(), field(path, "id"), out);
        }
        if (required(f.getVariable(), field(path, "variable"), out)) {
            minLength(f.getVariable(), field(path, "variable"), out);
        }
        String targetsPath = field(path, "targets");
        if (required(f.getTargets(), targetsPath, out)) {
            items(f.getTargets(), targetsPath, out, (t, p, o) -> minLength(t, p, o));
        }
    }

    private void widget(Widget w, String path, Layout.Mode mode, List<Violation> out) {
        if (required(w.getId(), field(path, "id"), out)) {
            minLength(w.getId(), field(path, "id"), out);
        }
        if (required(w.getType(), field(path, "type"), out)) {
            minLength(w.getType(), field(path, "type"), out);
        }
        if (required(w.getTypeVersion(), field(path, "typeVersion"), out)) {
            minimum(w.getTypeVersion(), 1, field(path, "typeVersion"), out);
        }
        String placementPath = field(path, "placement");
        if (required(w.getPlacement(), placementPath, out)) {
            placement(w.getPlacement(), placementPath, mode, out);
        }
        if (w.getData() != null) {
            data(w.getData(), field(path, "data"), out);
        }
        if (w.getStyle() != null) {
            style(w.getStyle(), field(path, "style"), out);
        }
        if (w.getParent() != null) {
            String parentPath = field(path, "parent");
            if (required(w.getParent().getId(), field(parentPath, "id"), out)) {
                minLength(w.getParent().getId(), field(parentPath, "id"), out);
            }
            minLength(w.getParent().getSlot(), field(parentPath, "slot"), out);
        }
        items(w.getInteractions(), field(path, "interactions"), out, (it, p, o) -> {
            if (required(it.getEvent(), field(p, "event"), o)) {
                minLength(it.getEvent(), field(p, "event"), o);
            }
            if (required(it.getVariable(), field(p, "variable"), o)) {
                minLength(it.getVariable(), field(p, "variable"), o);
            }
        });
    }

    private void style(WidgetStyle s, String path, List<Violation> out) {
        minLength(s.getBackground(), field(path, "background"), out);
        minLength(s.getBorderColor(), field(path, "borderColor"), out);
        minLength(s.getTextColor(), field(path, "textColor"), out);
        minimum(s.getBorderWidth(), 0, field(path, "borderWidth"), out);
        minimum(s.getRadius(), 0, field(path, "radius"), out);
        minimum(s.getPadding(), 0, field(path, "padding"), out);
    }

    private void placement(Placement p, String path, Layout.Mode mode, List<Violation> out) {
        gridCell(p.getLg(), field(path, "lg"), out);
        gridCell(p.getMd(), field(path, "md"), out);
        gridCell(p.getSm(), field(path, "sm"), out);
        gridCell(p.getXs(), field(path, "xs"), out);
        minimum(p.getW(), 1, field(path, "w"), out);
        minimum(p.getH(), 1, field(path, "h"), out);
        if (mode == Layout.Mode.GRID) {
            required(p.getLg(), field(path, "lg"), out);
        } else if (mode == Layout.Mode.CANVAS) {
            required(p.getX(), field(path, "x"), out);
            required(p.getY(), field(path, "y"), out);
            required(p.getW(), field(path, "w"), out);
            required(p.getH(), field(path, "h"), out);
        }
    }

    private void gridCell(GridCell c, String path, List<Violation> out) {
        if (c == null) {
            return;
        }
        if (required(c.getX(), field(path, "x"), out)) {
            minimum(c.getX(), 0, field(path, "x"), out);
        }
        if (required(c.getY(), field(path, "y"), out)) {
            minimum(c.getY(), 0, field(path, "y"), out);
        }
        if (required(c.getW(), field(path, "w"), out)) {
            minimum(c.getW(), 1, field(path, "w"), out);
        }
        if (required(c.getH(), field(path, "h"), out)) {
            minimum(c.getH(), 1, field(path, "h"), out);
        }
    }

    private void data(WidgetData d, String path, List<Violation> out) {
        if (required(d.getDataset(), field(path, "dataset"), out)) {
            minLength(d.getDataset(), field(path, "dataset"), out);
        }
        mapNotNullValues(d.getMapping(), field(path, "mapping"), out);
    }

    /** Tipos de nó do blueprint (RFC-004, seção 1.3). */
    static final Set<String> BLUEPRINT_KINDS = Set.of("widget", "condition", "transform", "variable", "timer", "visibility",
            "popup", "navigate", "stream");
    static final Set<String> BLUEPRINT_TARGET_TYPES = Set.of("group", "dashboard", "route");

    /** Nós e ligações como o esquema descreve; a configuração de cada nó é conferida pelo núcleo ao salvar. */
    private void blueprint(Blueprint b, String path, List<Violation> out) {
        items(b.getNodes(), field(path, "nodes"), out, (n, p, o) -> {
            text(n, "id", p, true, o);
            if (mapRequired(n, "kind", p, o) && !BLUEPRINT_KINDS.contains(n.get("kind"))) {
                o.add(Violation.of(field(p, "kind"), ViolationCodes.ENUM));
            }
            number(n, "x", p, true, o);
            number(n, "y", p, true, o);
            text(n, "ref", p, false, o);
            text(n, "expr", p, false, o);
            text(n, "key", p, false, o);
            if (n.containsKey("intervalSeconds")) {
                Object v = n.get("intervalSeconds");
                if (!(v instanceof Integer || v instanceof Long)) {
                    o.add(Violation.of(field(p, "intervalSeconds"), ViolationCodes.TYPE));
                } else if (((Number) v).longValue() < 1) {
                    o.add(Violation.of(field(p, "intervalSeconds"), ViolationCodes.MINIMUM, "limit", 1));
                }
            }
            if (n.containsKey("targets")) {
                if (!(n.get("targets") instanceof List<?> l)) {
                    o.add(Violation.of(field(p, "targets"), ViolationCodes.TYPE));
                } else {
                    for (int i = 0; i < l.size(); i++) {
                        if (!(l.get(i) instanceof String)) {
                            o.add(Violation.of(index(field(p, "targets"), i), ViolationCodes.TYPE));
                        }
                    }
                }
            }
            if (n.containsKey("target")) {
                String tp = field(p, "target");
                if (!(n.get("target") instanceof Map<?, ?> target)) {
                    o.add(Violation.of(tp, ViolationCodes.TYPE));
                } else {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> tg = (Map<String, Object>) target;
                    if (mapRequired(tg, "type", tp, o) && !BLUEPRINT_TARGET_TYPES.contains(tg.get("type"))) {
                        o.add(Violation.of(field(tp, "type"), ViolationCodes.ENUM));
                    }
                    text(tg, "ref", tp, false, o);
                    text(tg, "slot", tp, false, o);
                    text(tg, "route", tp, false, o);
                    textMap(tg, "params", tp, o);
                    textMap(tg, "variables", tp, o);
                }
            }
        });
        items(b.getEdges(), field(path, "edges"), out, (e, p, o) -> {
            text(e, "from", p, true, o);
            text(e, "to", p, true, o);
        });
    }

    private static boolean mapRequired(Map<String, Object> m, String name, String path, List<Violation> out) {
        if (!m.containsKey(name)) {
            out.add(Violation.of(field(path, name), ViolationCodes.REQUIRED));
            return false;
        }
        return true;
    }

    /** Texto do esquema num mapa: ausente (se obrigatório), de outro tipo ou vazio quando obrigatório. */
    private static void text(Map<String, Object> m, String name, String path, boolean obrigatorio, List<Violation> out) {
        if (!m.containsKey(name)) {
            if (obrigatorio) {
                out.add(Violation.of(field(path, name), ViolationCodes.REQUIRED));
            }
            return;
        }
        if (!(m.get(name) instanceof String s)) {
            out.add(Violation.of(field(path, name), ViolationCodes.TYPE));
        } else if (obrigatorio && s.isEmpty()) {
            out.add(Violation.of(field(path, name), ViolationCodes.MIN_LENGTH, "limit", 1));
        }
    }

    private static void number(Map<String, Object> m, String name, String path, boolean obrigatorio, List<Violation> out) {
        if (!m.containsKey(name)) {
            if (obrigatorio) {
                out.add(Violation.of(field(path, name), ViolationCodes.REQUIRED));
            }
            return;
        }
        if (!(m.get(name) instanceof Number)) {
            out.add(Violation.of(field(path, name), ViolationCodes.TYPE));
        }
    }

    private static void textMap(Map<String, Object> m, String name, String path, List<Violation> out) {
        if (!m.containsKey(name)) {
            return;
        }
        if (!(m.get(name) instanceof Map<?, ?> mapa)) {
            out.add(Violation.of(field(path, name), ViolationCodes.TYPE));
            return;
        }
        mapa.forEach((k, v) -> {
            if (!(v instanceof String)) {
                out.add(Violation.of(field(field(path, name), String.valueOf(k)), ViolationCodes.TYPE));
            }
        });
    }

    // ---------------------------------------------------------------------------------------------
    // Fase semântica: regras do núcleo fora do esquema

    private void semanticRules(Dashboard d, List<Violation> out) {
        unique(d.getWidgets(), Widget::getId, field(JsonPath.ROOT, "widgets"), "id", out);
        unique(d.getFilters(), Filter::getId, field(JsonPath.ROOT, "filters"), "id", out);
        unique(d.getVariables(), Variable::getKey, field(JsonPath.ROOT, "variables"), "key", out);
        parents(d.getWidgets(), out);
    }

    /** Tipos de widget que contêm outros (ADR-022). */
    static final Set<String> STRUCTURE_TYPES = Set.of("tabs", "container", "group", "carousel");
    /** Níveis de estrutura acima de um widget: regra do formato, não parâmetro (ADR-022, item 5). */
    static final int MAX_STRUCTURE_DEPTH = 3;

    /** Regras do widget pai (ADR-022): pai existente, de estrutura, sem ciclo, profundidade e slot. */
    private void parents(List<Widget> widgets, List<Violation> out) {
        if (widgets == null) {
            return;
        }
        Map<String, Widget> byId = new HashMap<>();
        for (Widget w : widgets) {
            byId.putIfAbsent(w.getId(), w);
        }
        String list = field(JsonPath.ROOT, "widgets");
        for (int i = 0; i < widgets.size(); i++) {
            Widget w = widgets.get(i);
            WidgetParent parent = w.getParent();
            if (parent == null) {
                continue;
            }
            String path = field(index(list, i), "parent");
            Widget p = byId.get(parent.getId());
            if (p == null) {
                out.add(Violation.of(field(path, "id"), ViolationCodes.PARENT_NOT_FOUND, "value", parent.getId()));
                continue;
            }
            if (!STRUCTURE_TYPES.contains(p.getType())) {
                out.add(Violation.of(field(path, "id"), ViolationCodes.PARENT_NOT_STRUCTURE, "type", p.getType()));
                continue;
            }
            int depth = 0;
            Set<String> seen = new HashSet<>();
            seen.add(w.getId());
            Widget current = p;
            boolean cycle = false;
            while (current != null) {
                if (!seen.add(current.getId())) {
                    cycle = true;
                    break;
                }
                depth++;
                current = current.getParent() == null ? null : byId.get(current.getParent().getId());
            }
            if (cycle) {
                out.add(Violation.of(field(path, "id"), ViolationCodes.PARENT_CYCLE));
                continue;
            }
            if (depth > MAX_STRUCTURE_DEPTH) {
                out.add(Violation.of(field(path, "id"), ViolationCodes.PARENT_TOO_DEEP, "limit", MAX_STRUCTURE_DEPTH));
            }
            List<String> slots = slots(p);
            if (slots != null && (parent.getSlot() == null || !slots.contains(parent.getSlot()))) {
                out.add(new Violation(field(path, "slot"), ViolationCodes.PARENT_SLOT,
                        Map.of("value", String.valueOf(parent.getSlot()), "allowed", List.copyOf(slots))));
            }
        }
    }

    /** Chaves de slot declaradas: {@code tabs} em {@code props.tabs}, {@code carousel} em {@code props.pages}; nulo nos demais. */
    private static List<String> slots(Widget p) {
        String prop = switch (p.getType()) {
            case "tabs" -> "tabs";
            case "carousel" -> "pages";
            default -> null;
        };
        if (prop == null) {
            return null;
        }
        List<String> keys = new ArrayList<>();
        Object declared = p.getProps() == null ? null : p.getProps().get(prop);
        if (declared instanceof List<?> l) {
            for (Object item : l) {
                if (item instanceof Map<?, ?> m && m.get("key") instanceof String k) {
                    keys.add(k);
                }
            }
        }
        return keys;
    }

    private static <T> void unique(List<T> list, java.util.function.Function<T, String> key, String path,
                                   String keyField, List<Violation> out) {
        if (list == null) {
            return;
        }
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < list.size(); i++) {
            String value = key.apply(list.get(i));
            if (!seen.add(value)) {
                out.add(Violation.of(field(index(path, i), keyField), ViolationCodes.DUPLICATE, "value", value));
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Auxiliares

    @FunctionalInterface
    private interface ItemCheck<T> {
        void check(T item, String path, List<Violation> out);
    }

    /** Lista do esquema: item nulo é erro de tipo; os demais passam pela regra do item. */
    private static <T> void items(List<T> list, String path, List<Violation> out, ItemCheck<T> check) {
        if (list == null) {
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            String itemPath = index(path, i);
            T item = list.get(i);
            if (item == null) {
                out.add(Violation.of(itemPath, ViolationCodes.TYPE, "actual", "null"));
            } else {
                check.check(item, itemPath, out);
            }
        }
    }

    private static void mapNotNullValues(Map<String, ?> map, String path, List<Violation> out) {
        if (map == null) {
            return;
        }
        map.forEach((k, v) -> {
            if (v == null) {
                out.add(Violation.of(field(path, k), ViolationCodes.TYPE, "actual", "null"));
            }
        });
    }

    private static boolean required(Object value, String path, List<Violation> out) {
        if (value == null) {
            out.add(Violation.of(path, ViolationCodes.REQUIRED));
            return false;
        }
        return true;
    }

    private static void minLength(String value, String path, List<Violation> out) {
        if (value != null && value.isEmpty()) {
            out.add(Violation.of(path, ViolationCodes.MIN_LENGTH, "limit", 1));
        }
    }

    private static void minimum(Integer value, int limit, String path, List<Violation> out) {
        if (value != null && value < limit) {
            out.add(Violation.of(path, ViolationCodes.MINIMUM, "limit", limit));
        }
    }
}
