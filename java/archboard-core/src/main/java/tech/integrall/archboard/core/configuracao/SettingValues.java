package tech.integrall.archboard.core.configuracao;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * Conversão e validação dos valores de parâmetro pelo tipo do catálogo. Um só lugar para o formato
 * aceito na configuração da instalação, na API e no armazenamento do tenant.
 */
public final class SettingValues {

    static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    private SettingValues() {
    }

    /**
     * Valor vindo da configuração da instalação: texto, ou lista de textos quando a fonte é uma lista
     * YAML.
     */
    public static Object fromConfig(SettingKey<?> key, Object raw) {
        try {
            Object value = switch (key.type()) {
                case TEXT, ENUM -> text(raw).trim();
                case INTEGER -> Integer.valueOf(text(raw).trim());
                case BOOLEAN -> parseBoolean(text(raw).trim());
                case DURATION -> Durations.parse(text(raw));
                case SIZE -> ByteSize.parse(text(raw));
                case LIST -> raw instanceof Collection<?> c ? c.stream().map(o -> o.toString().trim()).toList()
                        : splitList(text(raw));
                case INTEGER_MAP -> parseIntegerMap(text(raw));
            };
            check(key, value);
            return value;
        } catch (SettingException e) {
            throw e;
        } catch (RuntimeException e) {
            throw SettingException.invalid(key);
        }
    }

    /** Valor vindo da API ou do armazenamento, em JSON. */
    public static Object fromJson(SettingKey<?> key, JsonNode node) {
        if (node == null || node.isNull()) {
            throw SettingException.invalid(key);
        }
        Object value = switch (key.type()) {
            case TEXT, ENUM -> {
                requireType(key, node.isString());
                yield node.asString();
            }
            case INTEGER -> {
                requireType(key, node.isIntegralNumber() && node.canConvertToInt());
                yield node.intValue();
            }
            case BOOLEAN -> {
                requireType(key, node.isBoolean());
                yield node.booleanValue();
            }
            case DURATION -> {
                requireType(key, node.isString());
                yield parseOrInvalid(key, () -> Durations.parse(node.asString()));
            }
            case SIZE -> {
                requireType(key, node.isString());
                yield parseOrInvalid(key, () -> ByteSize.parse(node.asString()));
            }
            case LIST -> {
                requireType(key, node.isArray());
                List<String> items = new ArrayList<>();
                for (JsonNode item : node) {
                    requireType(key, item.isString());
                    items.add(item.asString());
                }
                yield List.copyOf(items);
            }
            case INTEGER_MAP -> {
                requireType(key, node.isObject());
                Map<String, Integer> map = new LinkedHashMap<>();
                for (Map.Entry<String, JsonNode> e : node.properties()) {
                    requireType(key, e.getValue().isIntegralNumber() && e.getValue().canConvertToInt());
                    map.put(e.getKey(), e.getValue().intValue());
                }
                yield java.util.Collections.unmodifiableMap(map);
            }
        };
        check(key, value);
        return value;
    }

    /** Forma JSON do valor, para a API e o armazenamento. Segredo nunca passa por aqui. */
    public static JsonNode toJson(SettingKey<?> key, Object value) {
        if (value == null) {
            return NODES.nullNode();
        }
        return switch (key.type()) {
            case TEXT, ENUM -> NODES.stringNode((String) value);
            case INTEGER -> NODES.numberNode((Integer) value);
            case BOOLEAN -> NODES.booleanNode((Boolean) value);
            case DURATION -> NODES.stringNode(Durations.format((Duration) value));
            case SIZE -> NODES.stringNode(value.toString());
            case LIST -> {
                ArrayNode array = NODES.arrayNode();
                ((List<?>) value).forEach(i -> array.add((String) i));
                yield array;
            }
            case INTEGER_MAP -> {
                ObjectNode obj = NODES.objectNode();
                ((Map<?, ?>) value).forEach((k, v) -> obj.put((String) k, (Integer) v));
                yield obj;
            }
        };
    }

    /** Faixa do catálogo: mínimo e valores permitidos. O limite da instalação é conferido por quem resolve. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void check(SettingKey<?> key, Object value) {
        if (key.min() != null && value instanceof Comparable c && !(value instanceof String)
                && c.compareTo(key.min()) < 0) {
            throw new SettingException(SettingException.BELOW_MINIMUM,
                    Map.of("key", key.key(), "minimum", display(key, key.min())));
        }
        if (key.type() == SettingType.INTEGER_MAP && key.min() != null) {
            for (Object v : ((Map<?, ?>) value).values()) {
                if (((Integer) v).compareTo((Integer) key.min()) < 0) {
                    throw new SettingException(SettingException.BELOW_MINIMUM, Map.of("key", key.key(), "minimum", key.min()));
                }
            }
        }
        if (!key.allowed().isEmpty()) {
            Collection<?> items = value instanceof Collection<?> c ? c : List.of(value);
            for (Object item : items) {
                if (!key.allowed().contains(item)) {
                    throw new SettingException(SettingException.NOT_ALLOWED,
                            Map.of("key", key.key(), "allowed", List.copyOf(new TreeSet<>(key.allowed()))));
                }
            }
        }
    }

    /** Valor como vai em mensagem e em extensão do {@code problem+json}: número como número, o resto como texto. */
    public static Object display(SettingKey<?> key, Object value) {
        if (key.type() == SettingType.INTEGER_MAP && !(value instanceof Map)) {
            return value;
        }
        JsonNode node = toJson(key, value);
        if (node.isNumber()) {
            return node.numberValue();
        }
        return node.isString() ? node.asString() : node.toString();
    }

    private static void requireType(SettingKey<?> key, boolean ok) {
        if (!ok) {
            throw SettingException.invalid(key);
        }
    }

    private static Object parseOrInvalid(SettingKey<?> key, java.util.function.Supplier<Object> parse) {
        try {
            return parse.get();
        } catch (RuntimeException e) {
            throw SettingException.invalid(key);
        }
    }

    private static String text(Object raw) {
        if (raw instanceof Collection<?> c) {
            return String.join(",", c.stream().map(Object::toString).toList());
        }
        return raw.toString();
    }

    private static boolean parseBoolean(String s) {
        return switch (s.toLowerCase(java.util.Locale.ROOT)) {
            case "true" -> true;
            case "false" -> false;
            default -> throw new IllegalArgumentException(s);
        };
    }

    private static List<String> splitList(String s) {
        if (s.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(s.split(",")).map(String::trim).filter(x -> !x.isEmpty()).toList();
    }

    /** Formato {@code lg 1200, md 996} ou {@code lg=1200,md=996}. */
    private static Map<String, Integer> parseIntegerMap(String s) {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (String part : s.split(",")) {
            String[] kv = part.trim().split("[\\s=:]+");
            if (kv.length != 2) {
                throw new IllegalArgumentException(part);
            }
            map.put(kv[0], Integer.valueOf(kv[1]));
        }
        return java.util.Collections.unmodifiableMap(map);
    }
}
