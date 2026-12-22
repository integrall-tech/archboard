package tech.integrall.archboard.core.dados.execucao;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinitions;
import tech.integrall.archboard.core.dados.definicao.ParamSpec;
import tools.jackson.databind.JsonNode;

/**
 * Valida os parâmetros do corpo de {@code POST /data} contra os declarados pelo dataset (RFC-002, seção
 * 4, passo 4). Nome reservado é recusado antes de qualquer outra regra (spec data-access, "Cliente tenta
 * informar o tenant").
 */
public final class CallParams {

    private CallParams() {
    }

    public static Map<String, Object> validate(JsonNode body, List<ParamSpec> declared) {
        Map<String, Object> values = new LinkedHashMap<>();
        if (body != null && !body.isNull() && !body.isMissingNode() && !body.isObject()) {
            throw new DataQueryException(DataQueryException.PARAM_INVALID, Map.of("name", "params"));
        }
        if (body != null && body.isObject()) {
            for (String name : body.propertyNames()) {
                if (DatasetDefinitions.RESERVED.contains(name) || name.startsWith("scope.")) {
                    throw new DataQueryException(DataQueryException.PARAM_RESERVED, Map.of("name", name));
                }
            }
            for (String name : body.propertyNames()) {
                if (declared.stream().noneMatch(p -> p.name().equals(name))) {
                    throw new DataQueryException(DataQueryException.PARAM_UNKNOWN, Map.of("name", name));
                }
            }
        }
        for (ParamSpec spec : declared) {
            JsonNode node = body == null ? null : body.get(spec.name());
            if (node == null || node.isNull()) {
                if (spec.required()) {
                    throw new DataQueryException(DataQueryException.PARAM_REQUIRED, Map.of("name", spec.name()));
                }
                continue;
            }
            values.put(spec.name(), convert(spec, node));
        }
        return values;
    }

    private static Object convert(ParamSpec spec, JsonNode node) {
        try {
            return switch (spec.type()) {
                case STRING -> option(spec, require(node.isString(), spec, node).asString());
                case INTEGER -> {
                    require(node.isIntegralNumber() && node.canConvertToLong(), spec, node);
                    yield node.longValue();
                }
                case NUMBER -> {
                    require(node.isNumber(), spec, node);
                    yield node.decimalValue();
                }
                case BOOLEAN -> require(node.isBoolean(), spec, node).booleanValue();
                case DATE -> LocalDate.parse(require(node.isString(), spec, node).asString());
                case DATE_RANGE -> {
                    require(node.isObject(), spec, node);
                    LocalDate inicio = LocalDate.parse(require(node.path("inicio").isString(), spec, node).path("inicio").asString());
                    LocalDate fim = LocalDate.parse(require(node.path("fim").isString(), spec, node).path("fim").asString());
                    if (fim.isBefore(inicio)) {
                        throw invalid(spec);
                    }
                    yield new DateRange(inicio, fim);
                }
                case STRING_LIST -> {
                    require(node.isArray(), spec, node);
                    List<String> items = new ArrayList<>();
                    for (JsonNode item : node) {
                        items.add(option(spec, require(item.isString(), spec, item).asString()));
                    }
                    yield List.copyOf(items);
                }
            };
        } catch (DateTimeParseException e) {
            throw invalid(spec);
        }
    }

    private static String option(ParamSpec spec, String value) {
        if (!spec.allows(value)) {
            throw new DataQueryException(DataQueryException.PARAM_INVALID_OPTION,
                    Map.of("name", spec.name(), "value", value));
        }
        return value;
    }

    private static JsonNode require(boolean ok, ParamSpec spec, JsonNode node) {
        if (!ok) {
            throw invalid(spec);
        }
        return node;
    }

    private static DataQueryException invalid(ParamSpec spec) {
        return new DataQueryException(DataQueryException.PARAM_INVALID,
                Map.of("name", spec.name(), "type", spec.type().value()));
    }

    /** Forma canônica dos parâmetros, para a chave de cache: ordem estável, valores em texto. */
    public static String canonical(Map<String, Object> values) {
        StringBuilder sb = new StringBuilder();
        new java.util.TreeMap<>(values).forEach((k, v) -> sb.append(k).append('=').append(v).append(';'));
        return sb.toString();
    }

}
