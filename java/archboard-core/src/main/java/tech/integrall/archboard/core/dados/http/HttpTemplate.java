package tech.integrall.archboard.core.dados.http;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import tech.integrall.archboard.core.dados.execucao.DateRange;
import tech.integrall.archboard.core.dados.execucao.ScopeBinding;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Variáveis do dataset {@code http} (RFC-002, seção 3.1): {@code {{param}}} e {@code {{param.inicio}}} /
 * {@code {{param.fim}}} de período, com os parâmetros do dataset, e {@code {{tenantId}}}, {@code {{userId}}} e
 * {@code {{scope.<atributo>}}}, com o escopo que o servidor injeta, como no dataset {@code sql}. O host nunca é
 * variável: as variáveis só entram no caminho, na query, nos cabeçalhos e no corpo.
 */
public final class HttpTemplate {

    /** {@code {{ nome }}}: letras, números, {@code _}, {@code -} e pontos. */
    static final Pattern VARIAVEL = Pattern.compile("\\{\\{\\s*([A-Za-z_][A-Za-z0-9_.-]*)\\s*}}");

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private HttpTemplate() {
    }

    /** Nomes usados num texto. */
    public static Set<String> names(String texto) {
        Set<String> out = new LinkedHashSet<>();
        if (texto != null) {
            Matcher m = VARIAVEL.matcher(texto);
            while (m.find()) {
                out.add(m.group(1));
            }
        }
        return out;
    }

    /** Nomes usados em qualquer texto de um JSON (chaves e valores). */
    public static Set<String> names(JsonNode json) {
        Set<String> out = new LinkedHashSet<>();
        if (json == null) {
            return out;
        }
        if (json.isString()) {
            out.addAll(names(json.asString()));
        } else if (json.isObject()) {
            json.properties().forEach(e -> {
                out.addAll(names(e.getKey()));
                out.addAll(names(e.getValue()));
            });
        } else if (json.isArray()) {
            json.values().forEach(v -> out.addAll(names(v)));
        }
        return out;
    }

    /** Valor de uma variável, ou {@code null} quando o parâmetro opcional não veio. */
    static Object value(String nome, Map<String, Object> params, ScopeBinding binding) {
        switch (nome) {
            case "tenantId":
                return binding.tenantId();
            case "userId":
                return binding.userId();
            default:
                break;
        }
        if (nome.startsWith("scope.")) {
            return binding.attributeValue();
        }
        int ponto = nome.indexOf('.');
        String base = ponto < 0 ? nome : nome.substring(0, ponto);
        Object v = params.get(base);
        if (ponto >= 0 && v instanceof DateRange r) {
            return nome.endsWith(".inicio") ? r.inicio() : r.fim();
        }
        return v;
    }

    static String text(Object v) {
        if (v == null) {
            return "";
        }
        if (v instanceof Collection<?> c) {
            return c.stream().map(HttpTemplate::text).collect(Collectors.joining(","));
        }
        if (v instanceof LocalDate d) {
            return d.toString();
        }
        return String.valueOf(v);
    }

    /** Caminho e query: cada valor codificado para URL (espaço como {@code %20}). */
    public static String renderUrl(String texto, Map<String, Object> params, ScopeBinding binding) {
        return replace(texto, nome -> URLEncoder.encode(text(value(nome, params, binding)), StandardCharsets.UTF_8)
                .replace("+", "%20"));
    }

    /** Cabeçalho: o valor como texto; quebra de linha é recusada por quem chama. */
    public static String renderText(String texto, Map<String, Object> params, ScopeBinding binding) {
        return replace(texto, nome -> text(value(nome, params, binding)));
    }

    /**
     * Corpo JSON: texto que é só {@code {{x}}} vira o valor com o tipo dele (número, lista, data como texto);
     * variável no meio de um texto é interpolada como texto.
     */
    public static JsonNode renderJson(JsonNode json, Map<String, Object> params, ScopeBinding binding) {
        if (json == null) {
            return null;
        }
        if (json.isString()) {
            Matcher m = VARIAVEL.matcher(json.asString());
            if (m.matches()) {
                Object v = value(m.group(1), params, binding);
                return MAPPER.valueToTree(v instanceof LocalDate d ? d.toString() : v);
            }
            return MAPPER.getNodeFactory().stringNode(renderText(json.asString(), params, binding));
        }
        if (json.isObject()) {
            ObjectNode out = MAPPER.createObjectNode();
            json.properties().forEach(e -> out.set(renderText(e.getKey(), params, binding), renderJson(e.getValue(), params, binding)));
            return out;
        }
        if (json.isArray()) {
            ArrayNode out = MAPPER.createArrayNode();
            json.values().forEach(v -> out.add(renderJson(v, params, binding)));
            return out;
        }
        return json;
    }

    private static String replace(String texto, java.util.function.Function<String, String> f) {
        Matcher m = VARIAVEL.matcher(texto);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(out, Matcher.quoteReplacement(f.apply(m.group(1))));
        }
        m.appendTail(out);
        return out.toString();
    }
}
