package tech.integrall.archboard.core.blueprint;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import tech.integrall.archboard.core.painel.Violation;
import tech.integrall.archboard.core.painel.modelo.Blueprint;
import tech.integrall.archboard.core.painel.modelo.Dashboard;
import tech.integrall.archboard.core.painel.modelo.Variable;
import tech.integrall.archboard.core.painel.modelo.Widget;

/**
 * Regras do blueprint que o esquema não cobre (RFC-004, seção 1.3; spec blueprint, "Validação do grafo"): ids
 * únicos, ligações entre nós e portas que existem, configuração de cada tipo de nó, expressões válidas pelo
 * interpretador do núcleo, ciclo só através de {@code timer} e destino de {@code navigate}. Na publicação, também
 * os nós órfãos (widget removido).
 *
 * <p>As portas do nó {@code widget} vêm das {@code actions} e {@code events} da definição do widget, que fica no
 * pacote React e pode ser do hospedeiro: aqui só o formato do nome é conferido; o editor confere o resto.
 */
public final class BlueprintValidator {

    /** Códigos de violação do blueprint. */
    public static final String DUPLICATE_NODE = "blueprint.node.duplicate";
    public static final String NODE_CONFIG = "blueprint.node.config";
    public static final String NODE_ORPHAN = "blueprint.node.orphan";
    public static final String EDGE_FORMAT = "blueprint.edge.format";
    public static final String EDGE_NODE = "blueprint.edge.node-not-found";
    public static final String EDGE_PORT = "blueprint.edge.port";
    public static final String CYCLE = "blueprint.cycle";
    public static final String EXPRESSION = "blueprint.expression.invalid";
    public static final String VARIABLE = "blueprint.variable.not-found";
    public static final String ROUTE = "blueprint.navigate.route";
    public static final String SLOT = "blueprint.slot.not-allowed";
    public static final String POPUP_GROUP = "blueprint.popup.not-popup-group";
    public static final String TIMER_MINIMUM = "blueprint.timer.minimum";

    /** Portas de entrada e de saída por tipo de nó (RFC-004, seção 1.3). */
    private record Portas(Set<String> entradas, Set<String> saidas) {
    }

    private static final Map<String, Portas> PORTAS = Map.of(
            "condition", new Portas(Set.of("in"), Set.of("true", "false")),
            "transform", new Portas(Set.of("in"), Set.of("out")),
            "variable", new Portas(Set.of("set"), Set.of("changed")),
            "timer", new Portas(Set.of("start", "stop"), Set.of("tick")),
            "visibility", new Portas(Set.of("show", "hide", "toggle"), Set.of()),
            "popup", new Portas(Set.of("open", "close"), Set.of("closed")),
            "navigate", new Portas(Set.of("go"), Set.of()),
            "stream", new Portas(Set.of(), Set.of("message")));

    private static final Pattern PORTA_DE_WIDGET = Pattern.compile("[A-Za-z][A-Za-z0-9_-]{0,99}");

    /**
     * O que vem do tenant para a validação.
     *
     * @param limites          limites da linguagem de expressões
     * @param minRefreshSeconds piso do {@code timer} ({@code data.min-refresh})
     * @param rotas            rotas de {@code blueprint.navigate-routes}
     * @param slots            slots de {@code publish.slots}; vazio aceita qualquer slot
     */
    public record Contexto(LimitesDeExpressao limites, long minRefreshSeconds, List<String> rotas, List<String> slots) {
    }

    private BlueprintValidator() {
    }

    /** Violação com vários parâmetros (pares nome, valor). */
    private static Violation violacao(String path, String code, Object... pares) {
        Map<String, Object> params = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pares.length; i += 2) {
            params.put((String) pares[i], pares[i + 1]);
        }
        return new Violation(path, code, params);
    }

    /**
     * @param publicacao na publicação, nós que apontam para widget que não existe também são recusados
     */
    public static List<Violation> validar(Dashboard d, Contexto ctx, boolean publicacao) {
        Blueprint b = d.getBlueprint();
        List<Violation> out = new ArrayList<>();
        if (b == null || b.getNodes() == null) {
            return out;
        }
        Map<String, Widget> widgets = new HashMap<>();
        if (d.getWidgets() != null) {
            d.getWidgets().forEach(w -> widgets.put(w.getId(), w));
        }
        Set<String> variaveis = new HashSet<>();
        if (d.getVariables() != null) {
            d.getVariables().stream().map(Variable::getKey).forEach(variaveis::add);
        }

        Map<String, String> kindPorNo = new LinkedHashMap<>();
        for (int i = 0; i < b.getNodes().size(); i++) {
            Map<String, Object> n = b.getNodes().get(i);
            String path = "$.blueprint.nodes[" + i + "]";
            String id = (String) n.get("id");
            if (kindPorNo.containsKey(id)) {
                out.add(Violation.of(path + ".id", DUPLICATE_NODE, "value", id));
                continue;
            }
            kindPorNo.put(id, (String) n.get("kind"));
            no(n, path, ctx, widgets, variaveis, publicacao, out);
        }

        // Ligações: nós que existem; porta de saída na origem e de entrada no destino.
        Map<String, List<String>> saidas = new HashMap<>();
        List<Map<String, Object>> edges = b.getEdges() == null ? List.of() : b.getEdges();
        for (int i = 0; i < edges.size(); i++) {
            Map<String, Object> e = edges.get(i);
            String path = "$.blueprint.edges[" + i + "]";
            String[] de = ponta((String) e.get("from"));
            String[] para = ponta((String) e.get("to"));
            if (de == null || para == null) {
                out.add(Violation.of(path + (de == null ? ".from" : ".to"), EDGE_FORMAT));
                continue;
            }
            boolean ok = porta(de, kindPorNo, false, path + ".from", out) & porta(para, kindPorNo, true, path + ".to", out);
            if (ok) {
                saidas.computeIfAbsent(de[0], k -> new ArrayList<>()).add(para[0]);
            }
        }
        ciclos(kindPorNo, saidas, out);
        return out;
    }

    private static String[] ponta(String s) {
        int i = s.indexOf(':');
        if (i <= 0 || i == s.length() - 1 || s.indexOf(':', i + 1) >= 0) {
            return null;
        }
        return new String[] {s.substring(0, i), s.substring(i + 1)};
    }

    private static boolean porta(String[] ponta, Map<String, String> kindPorNo, boolean entrada, String path, List<Violation> out) {
        String kind = kindPorNo.get(ponta[0]);
        if (kind == null) {
            out.add(Violation.of(path, EDGE_NODE, "node", ponta[0]));
            return false;
        }
        boolean existe = kind.equals("widget") ? PORTA_DE_WIDGET.matcher(ponta[1]).matches()
                : (entrada ? PORTAS.get(kind).entradas() : PORTAS.get(kind).saidas()).contains(ponta[1]);
        if (!existe) {
            out.add(violacao(path, EDGE_PORT, "node", ponta[0], "port", ponta[1]));
        }
        return existe;
    }

    /** Ciclo que não passa por {@code timer}: sem os timers, o grafo restante tem de ser acíclico. */
    private static void ciclos(Map<String, String> kindPorNo, Map<String, List<String>> saidas, List<Violation> out) {
        Map<String, Integer> estado = new HashMap<>();
        for (String inicio : kindPorNo.keySet()) {
            if ("timer".equals(kindPorNo.get(inicio)) || estado.containsKey(inicio)) {
                continue;
            }
            // Busca em profundidade iterativa: 1 = na pilha, 2 = concluído.
            Deque<String[]> pilha = new ArrayDeque<>();
            pilha.push(new String[] {inicio, "0"});
            estado.put(inicio, 1);
            while (!pilha.isEmpty()) {
                String[] topo = pilha.peek();
                List<String> prox = saidas.getOrDefault(topo[0], List.of());
                int i = Integer.parseInt(topo[1]);
                if (i >= prox.size()) {
                    estado.put(topo[0], 2);
                    pilha.pop();
                    continue;
                }
                topo[1] = Integer.toString(i + 1);
                String v = prox.get(i);
                if ("timer".equals(kindPorNo.get(v))) {
                    continue;
                }
                Integer s = estado.get(v);
                if (s == null) {
                    estado.put(v, 1);
                    pilha.push(new String[] {v, "0"});
                } else if (s == 1) {
                    out.add(Violation.of("$.blueprint.edges", CYCLE, "node", v));
                    return;
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void no(Map<String, Object> n, String path, Contexto ctx, Map<String, Widget> widgets, Set<String> variaveis,
                           boolean publicacao, List<Violation> out) {
        String kind = (String) n.get("kind");
        switch (kind) {
            case "widget", "stream" -> refDeWidget(n.get("ref"), path + ".ref", widgets, publicacao, out);
            case "condition", "transform" -> expressao(n.get("expr"), true, path + ".expr", ctx, out);
            case "variable" -> {
                Object key = n.get("key");
                if (!(key instanceof String k) || k.isEmpty()) {
                    out.add(Violation.of(path + ".key", NODE_CONFIG, "field", "key"));
                } else if (!variaveis.contains(k)) {
                    out.add(Violation.of(path + ".key", VARIABLE, "key", k));
                }
                expressao(n.get("expr"), false, path + ".expr", ctx, out);
            }
            case "timer" -> {
                Object s = n.get("intervalSeconds");
                if (!(s instanceof Number num)) {
                    out.add(Violation.of(path + ".intervalSeconds", NODE_CONFIG, "field", "intervalSeconds"));
                } else if (num.longValue() < ctx.minRefreshSeconds()) {
                    out.add(violacao(path + ".intervalSeconds", TIMER_MINIMUM, "limit", ctx.minRefreshSeconds(),
                            "setting", "data.min-refresh"));
                }
            }
            case "visibility" -> {
                Object t = n.get("targets");
                if (!(t instanceof List<?> l) || l.isEmpty()) {
                    out.add(Violation.of(path + ".targets", NODE_CONFIG, "field", "targets"));
                } else {
                    for (int i = 0; i < l.size(); i++) {
                        refDeWidget(l.get(i), path + ".targets[" + i + "]", widgets, publicacao, out);
                    }
                }
            }
            case "popup", "navigate" -> {
                if (!(n.get("target") instanceof Map<?, ?> m)) {
                    out.add(Violation.of(path + ".target", NODE_CONFIG, "field", "target"));
                    return;
                }
                destino((Map<String, Object>) m, kind, path + ".target", ctx, widgets, publicacao, out);
            }
            default -> {
            }
        }
    }

    private static void refDeWidget(Object ref, String path, Map<String, Widget> widgets, boolean publicacao, List<Violation> out) {
        if (!(ref instanceof String r) || r.isEmpty()) {
            out.add(Violation.of(path, NODE_CONFIG, "field", "ref"));
        } else if (publicacao && !widgets.containsKey(r)) {
            out.add(Violation.of(path, NODE_ORPHAN, "widget", r));
        }
    }

    @SuppressWarnings("unchecked")
    private static void destino(Map<String, Object> t, String kind, String path, Contexto ctx, Map<String, Widget> widgets,
                                boolean publicacao, List<Violation> out) {
        String tipo = (String) t.get("type");
        boolean aceito = kind.equals("popup") ? !"route".equals(tipo) : !"group".equals(tipo);
        if (!aceito) {
            out.add(Violation.of(path + ".type", NODE_CONFIG, "field", "type"));
            return;
        }
        switch (tipo) {
            case "group" -> {
                Object ref = t.get("ref");
                refDeWidget(ref, path + ".ref", widgets, publicacao, out);
                Widget w = ref instanceof String r ? widgets.get(r) : null;
                if (w != null && (!"group".equals(w.getType()) || !Boolean.TRUE.equals(w.getPopupOnly()))) {
                    out.add(Violation.of(path + ".ref", POPUP_GROUP, "widget", w.getId()));
                }
            }
            case "dashboard" -> {
                Object slot = t.get("slot");
                if (!(slot instanceof String s) || s.isEmpty()) {
                    out.add(Violation.of(path + ".slot", NODE_CONFIG, "field", "slot"));
                } else if (!ctx.slots().isEmpty() && !ctx.slots().contains(s)) {
                    out.add(violacao(path + ".slot", SLOT, "slot", s, "setting", "publish.slots"));
                }
                expressoes(t.get("variables"), path + ".variables", ctx, out);
            }
            default -> {
                Object route = t.get("route");
                if (!(route instanceof String r) || r.isEmpty()) {
                    out.add(Violation.of(path + ".route", NODE_CONFIG, "field", "route"));
                } else if (!ctx.rotas().contains(r)) {
                    // Só rota declarada pelo hospedeiro: endereço externo nunca está na lista.
                    out.add(violacao(path + ".route", ROUTE, "route", r, "setting", "blueprint.navigate-routes"));
                }
                expressoes(t.get("params"), path + ".params", ctx, out);
            }
        }
    }

    private static void expressoes(Object mapa, String path, Contexto ctx, List<Violation> out) {
        if (mapa instanceof Map<?, ?> m) {
            m.forEach((k, v) -> expressao(v, true, path + "." + k, ctx, out));
        }
    }

    private static void expressao(Object expr, boolean obrigatoria, String path, Contexto ctx, List<Violation> out) {
        if (expr == null) {
            if (obrigatoria) {
                out.add(Violation.of(path, NODE_CONFIG, "field", path.substring(path.lastIndexOf('.') + 1)));
            }
            return;
        }
        ErroDeExpressao erro = Expressoes.validar(String.valueOf(expr), ctx.limites());
        if (erro != null) {
            out.add(violacao(path, EXPRESSION, "reason", erro.motivo(), "position", erro.posicao()));
        }
    }
}
