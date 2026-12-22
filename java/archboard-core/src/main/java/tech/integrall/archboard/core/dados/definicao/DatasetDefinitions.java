package tech.integrall.archboard.core.dados.definicao;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import tech.integrall.archboard.core.dados.sql.ParsedSql;
import tech.integrall.archboard.core.dados.sql.SqlDialect;
import tech.integrall.archboard.core.dados.sql.SqlLexer;
import tech.integrall.archboard.core.dados.sql.SqlRejectedException;
import tech.integrall.archboard.core.erro.InvalidDocumentException;
import tech.integrall.archboard.core.painel.Violation;
import tools.jackson.databind.JsonNode;

/**
 * Leitura e validação da definição de dataset ao salvar (RFC-002, seções 2 e 5; tarefa 4.1).
 *
 * <p>Regras: chave e nome; tipo conhecido e implementado; regra de tenant declarada e, em {@code sql},
 * {@code required} exige {@code :tenantId}; {@code global} só na plataforma; escopo por atributo exige o
 * atributo e, em {@code sql}, o uso de {@code :scope.<atributo>}; nome de parâmetro não reservado;
 * SQL de instrução única de leitura, só com parâmetros conhecidos; limites positivos.
 */
public final class DatasetDefinitions {

    /** Código do problema, com a lista de violações. */
    public static final String INVALID = "dataset.invalid";

    /** Nomes que o cliente nunca informa: o núcleo injeta (ADR-007, item 3). */
    public static final Set<String> RESERVED = Set.of("tenantId", "userId", "scope");

    private static final Pattern KEY = Pattern.compile("[a-z0-9][a-z0-9_.-]{0,99}");
    private static final Pattern IDENT = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,62}");

    private DatasetDefinitions() {
    }

    /**
     * @param document  JSON da definição
     * @param platform  se o dataset é da plataforma (permite {@code scope.tenant: "global"})
     * @param dialect   dialeto da conexão, para dataset {@code sql}
     */
    public static DatasetDefinition parse(JsonNode document, boolean platform, SqlDialect dialect) {
        List<Violation> v = new ArrayList<>();
        if (document == null || !document.isObject()) {
            throw invalid(List.of(Violation.of("$", "type", "expected", "object")));
        }
        String key = text(document, "key", v, true);
        if (key != null && !KEY.matcher(key).matches()) {
            v.add(Violation.of("$.key", "pattern", "pattern", KEY.pattern()));
        }
        String name = text(document, "name", v, true);

        String typeText = text(document, "type", v, true);
        DatasetType type = typeText == null ? null : DatasetType.of(typeText).orElse(null);
        if (typeText != null && type == null) {
            v.add(Violation.of("$.type", "enum"));
        } else if (type != null && !type.implemented()) {
            v.add(Violation.of("$.type", "dataset.type.not-implemented", "type", type.value()));
        }

        ScopeRule scope = scope(document.get("scope"), platform, v);
        List<ParamSpec> params = params(document.get("params"), v);
        List<OutputField> output = output(document.get("output"), v);

        JsonNode definition = document.get("definition");
        if (definition == null || !definition.isObject()) {
            v.add(Violation.of("$.definition", "required"));
            definition = null;
        }
        String connection = null;
        if (type == DatasetType.SQL && definition != null) {
            connection = text(document, "connection", v, true);
            sql(definition, scope, params, dialect == null ? SqlDialect.POSTGRESQL : dialect, v);
        } else if (type == DatasetType.STATIC && definition != null) {
            JsonNode rows = definition.get("rows");
            if (rows == null || !rows.isArray()) {
                v.add(Violation.of("$.definition.rows", "required"));
            } else {
                for (int i = 0; i < rows.size(); i++) {
                    if (!rows.get(i).isObject()) {
                        v.add(Violation.of("$.definition.rows[" + i + "]", "type", "expected", "object"));
                    }
                }
            }
            if (scope != null && scope.byAttribute()) {
                v.add(Violation.of("$.scope.user", "dataset.scope.by-attribute-unsupported", "type", "static"));
            }
            // Na plataforma, as mesmas linhas valem para todo tenant: só pode ser global, nunca "required".
            if (platform && scope != null && scope.tenant() != TenantRule.GLOBAL) {
                v.add(Violation.of("$.scope.tenant", "dataset.static.platform-must-be-global"));
            }
        } else if (type == DatasetType.HTTP && definition != null) {
            connection = text(document, "connection", v, true);
            http(definition, scope, params, v);
        } else if (type == DatasetType.STREAM && definition != null) {
            connection = text(document, "connection", v, true);
            stream(definition, scope, v);
            if (!params.isEmpty()) {
                v.add(Violation.of("$.params", "dataset.stream.params-unsupported"));
            }
        } else if (type == DatasetType.PROVIDER && definition != null) {
            if (!definition.path("provider").isString() || definition.path("provider").asString().isBlank()) {
                v.add(Violation.of("$.definition.provider", "required"));
            }
        }

        Integer ttl = positiveInt(document.path("cache"), "ttlSeconds", "$.cache.ttlSeconds", 0, v);
        Integer maxRows = positiveInt(document.path("limits"), "maxRows", "$.limits.maxRows", 1, v);
        Integer timeout = positiveInt(document.path("limits"), "timeoutSeconds", "$.limits.timeoutSeconds", 1, v);

        if (!v.isEmpty()) {
            throw invalid(v);
        }
        return new DatasetDefinition(key, name, type, connection, scope, params, definition, output, ttl, maxRows,
                timeout, document);
    }

    private static ScopeRule scope(JsonNode node, boolean platform, List<Violation> v) {
        if (node == null || !node.isObject()) {
            v.add(Violation.of("$.scope", "required"));
            return null;
        }
        String tenantText = node.path("tenant").isString() ? node.path("tenant").asString() : null;
        TenantRule tenant = tenantText == null ? null : TenantRule.of(tenantText).orElse(null);
        if (tenant == null) {
            v.add(Violation.of("$.scope.tenant", tenantText == null ? "required" : "enum"));
        } else if (tenant == TenantRule.GLOBAL && !platform) {
            v.add(Violation.of("$.scope.tenant", "dataset.scope.global-only-platform"));
        }
        String user = node.path("user").isString() ? node.path("user").asString() : "none";
        boolean byAttribute = user.equals("by-attribute");
        if (!byAttribute && !user.equals("none")) {
            v.add(Violation.of("$.scope.user", "enum"));
        }
        String attribute = null;
        if (byAttribute) {
            attribute = node.path("attribute").isString() ? node.path("attribute").asString() : null;
            if (attribute == null || !IDENT.matcher(attribute).matches()) {
                v.add(Violation.of("$.scope.attribute", "required"));
            }
        }
        Set<String> bypass = new LinkedHashSet<>();
        JsonNode roles = node.get("bypassRoles");
        if (roles != null) {
            if (!roles.isArray()) {
                v.add(Violation.of("$.scope.bypassRoles", "type", "expected", "array"));
            } else {
                for (JsonNode r : roles) {
                    if (r.isString() && !r.asString().isBlank()) {
                        bypass.add(r.asString());
                    } else {
                        v.add(Violation.of("$.scope.bypassRoles", "type", "expected", "string"));
                    }
                }
            }
        }
        return tenant == null ? null : new ScopeRule(tenant, byAttribute, attribute, bypass);
    }

    private static List<ParamSpec> params(JsonNode node, List<Violation> v) {
        List<ParamSpec> params = new ArrayList<>();
        if (node == null) {
            return params;
        }
        if (!node.isArray()) {
            v.add(Violation.of("$.params", "type", "expected", "array"));
            return params;
        }
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < node.size(); i++) {
            JsonNode p = node.get(i);
            String path = "$.params[" + i + "]";
            String name = p.path("name").isString() ? p.path("name").asString() : null;
            if (name == null || !IDENT.matcher(name).matches()) {
                v.add(Violation.of(path + ".name", "required"));
                continue;
            }
            if (RESERVED.contains(name)) {
                v.add(Violation.of(path + ".name", "dataset.param.reserved", "name", name));
            }
            if (!seen.add(name)) {
                v.add(Violation.of(path + ".name", "duplicate", "value", name));
            }
            String typeText = p.path("type").isString() ? p.path("type").asString() : null;
            ParamType type = typeText == null ? null : ParamType.of(typeText).orElse(null);
            if (type == null) {
                v.add(Violation.of(path + ".type", typeText == null ? "required" : "enum"));
                continue;
            }
            List<ParamOption> options = options(p.get("options"), type, path, v);
            if (options == null) {
                continue;
            }
            params.add(new ParamSpec(name, type, p.path("required").asBoolean(false), options));
        }
        return params;
    }

    /**
     * Opções declaradas de um parâmetro; {@code null} quando há violação (spec data-access, "Opções de
     * parâmetro").
     */
    private static List<ParamOption> options(JsonNode node, ParamType type, String path, List<Violation> v) {
        if (node == null || node.isNull()) {
            return List.of();
        }
        String at = path + ".options";
        if (!ParamSpec.acceptsOptions(type)) {
            v.add(Violation.of(at, "dataset.param.options-not-allowed", "type", type.value()));
            return null;
        }
        if (!node.isArray() || node.isEmpty()) {
            v.add(Violation.of(at, "type", "expected", "array"));
            return null;
        }
        List<ParamOption> options = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        boolean ok = true;
        for (int i = 0; i < node.size(); i++) {
            JsonNode o = node.get(i);
            String value = o.path("value").isString() ? o.path("value").asString() : null;
            if (value == null || value.isBlank()) {
                v.add(Violation.of(at + "[" + i + "].value", "required"));
                ok = false;
                continue;
            }
            if (!seen.add(value)) {
                v.add(Violation.of(at + "[" + i + "].value", "duplicate", "value", value));
                ok = false;
                continue;
            }
            options.add(new ParamOption(value, o.path("label").isString() ? o.path("label").asString() : null));
        }
        return ok ? options : null;
    }

    private static List<OutputField> output(JsonNode node, List<Violation> v) {
        List<OutputField> fields = new ArrayList<>();
        if (node == null) {
            return fields;
        }
        if (!node.isArray()) {
            v.add(Violation.of("$.output", "type", "expected", "array"));
            return fields;
        }
        for (int i = 0; i < node.size(); i++) {
            JsonNode f = node.get(i);
            if (!f.path("field").isString()) {
                v.add(Violation.of("$.output[" + i + "].field", "required"));
                continue;
            }
            fields.add(new OutputField(f.path("field").asString(), opt(f, "type"), opt(f, "role"), opt(f, "unit"),
                    opt(f, "format")));
        }
        return fields;
    }

    private static void sql(JsonNode definition, ScopeRule scope, List<ParamSpec> params, SqlDialect dialect,
                            List<Violation> v) {
        if (!definition.path("sql").isString()) {
            v.add(Violation.of("$.definition.sql", "required"));
            return;
        }
        ParsedSql parsed;
        try {
            parsed = SqlLexer.parse(definition.path("sql").asString(), dialect);
        } catch (SqlRejectedException e) {
            v.add(new Violation("$.definition.sql", e.code(), e.params()));
            return;
        }
        if (scope != null && scope.tenant() == TenantRule.REQUIRED && !parsed.references("tenantId")) {
            v.add(Violation.of("$.definition.sql", "dataset.tenant-rule.missing"));
        }
        if (scope != null && scope.byAttribute() && scope.attribute() != null
                && !parsed.references("scope." + scope.attribute())) {
            v.add(Violation.of("$.definition.sql", "dataset.scope.attribute-unused", "attribute", scope.attribute()));
        }
        for (String name : parsed.parameterNames()) {
            if (!known(name, scope, params)) {
                v.add(Violation.of("$.definition.sql", "dataset.sql.unknown-parameter", "name", name));
            }
        }
    }

    /** Cabeçalhos que o cliente HTTP controla: o dataset não pode defini-los. */
    private static final Set<String> CABECALHOS_RESERVADOS = Set.of("host", "content-length", "connection", "expect",
            "upgrade", "transfer-encoding", "te", "trailer", "keep-alive", "proxy-authorization", "proxy-connection");
    private static final Pattern NOME_DE_CABECALHO = Pattern.compile("[A-Za-z0-9-]{1,100}");

    /** Dataset {@code http} (RFC-002, seção 3.1; ADR-025, itens 5 a 7). */
    private static void http(JsonNode d, ScopeRule scope, List<ParamSpec> params, List<Violation> v) {
        String method = d.path("method").isString() ? d.path("method").asString() : "GET";
        if (!method.equals("GET") && !method.equals("POST")) {
            v.add(Violation.of("$.definition.method", "dataset.http.method", "method", method));
        }
        String path = d.path("path").isString() ? d.path("path").asString() : null;
        if (path == null || !path.startsWith("/") || path.startsWith("//") || path.contains("://") || path.contains("#")
                || path.chars().anyMatch(c -> c <= ' ')) {
            v.add(Violation.of("$.definition.path", path == null ? "required" : "dataset.http.path"));
        }
        JsonNode headers = d.get("headers");
        if (headers != null && !headers.isNull()) {
            if (!headers.isObject()) {
                v.add(Violation.of("$.definition.headers", "type", "expected", "object"));
            } else {
                headers.properties().forEach(e -> {
                    String nome = e.getKey();
                    if (!NOME_DE_CABECALHO.matcher(nome).matches()
                            || CABECALHOS_RESERVADOS.contains(nome.toLowerCase(java.util.Locale.ROOT))) {
                        v.add(Violation.of("$.definition.headers", "dataset.http.header", "name", nome));
                    } else if (!e.getValue().isString() || e.getValue().asString().contains("\r")
                            || e.getValue().asString().contains("\n")) {
                        v.add(Violation.of("$.definition.headers." + nome, "type", "expected", "string"));
                    }
                });
            }
        }
        JsonNode body = d.get("body");
        boolean temCorpo = body != null && !body.isNull();
        if (temCorpo && !method.equals("POST")) {
            v.add(Violation.of("$.definition.body", "dataset.http.body-without-post"));
        }
        String resultPath = d.path("resultPath").isString() ? d.path("resultPath").asString() : "$";
        if (tech.integrall.archboard.core.dados.http.JsonPathLite.parse(resultPath).isEmpty()) {
            v.add(Violation.of("$.definition.resultPath", "dataset.http.json-path", "path", resultPath));
        }
        JsonNode fields = d.get("fields");
        if (fields != null && !fields.isNull()) {
            if (!fields.isObject()) {
                v.add(Violation.of("$.definition.fields", "type", "expected", "object"));
            } else {
                fields.properties().forEach(e -> {
                    if (!e.getValue().isString()
                            || tech.integrall.archboard.core.dados.http.JsonPathLite.parse(e.getValue().asString()).isEmpty()) {
                        v.add(Violation.of("$.definition.fields." + e.getKey(), "dataset.http.json-path",
                                "path", e.getValue().isString() ? e.getValue().asString() : ""));
                    }
                });
            }
        }
        // Variáveis: só as conhecidas; a regra de tenant e o atributo de escopo precisam aparecer.
        Set<String> usadas = new LinkedHashSet<>();
        usadas.addAll(tech.integrall.archboard.core.dados.http.HttpTemplate.names(path));
        usadas.addAll(tech.integrall.archboard.core.dados.http.HttpTemplate.names(headers));
        usadas.addAll(tech.integrall.archboard.core.dados.http.HttpTemplate.names(body));
        for (String name : usadas) {
            if (!known(name, scope, params)) {
                v.add(Violation.of("$.definition", "dataset.http.unknown-variable", "name", name));
            }
        }
        if (scope != null && scope.tenant() == TenantRule.REQUIRED && !usadas.contains("tenantId")) {
            v.add(Violation.of("$.definition", "dataset.tenant-rule.missing"));
        }
        if (scope != null && scope.byAttribute() && scope.attribute() != null && !usadas.contains("scope." + scope.attribute())) {
            v.add(Violation.of("$.definition", "dataset.scope.attribute-unused", "attribute", scope.attribute()));
        }
    }

    /** Janela máxima do modo {@code append} (RFC-002, seção 3.2). */
    public static final int STREAM_MAX_WINDOW = 1000;

    /** Dataset {@code stream} (RFC-002, seção 3.2; ADR-011, adendo). */
    private static void stream(JsonNode d, ScopeRule scope, List<Violation> v) {
        boolean temTopico = d.path("topic").isString() && !d.path("topic").asString().isBlank();
        boolean temCaminho = d.path("path").isString() && !d.path("path").asString().isBlank();
        if (temTopico == temCaminho) {
            v.add(Violation.of("$.definition", "dataset.stream.topic-or-path"));
        }
        if (temTopico) {
            String topic = d.path("topic").asString();
            // Curingas só como nível inteiro: "+" em qualquer nível, "#" só no último.
            String[] niveis = topic.split("/", -1);
            for (int i = 0; i < niveis.length; i++) {
                String n = niveis[i];
                boolean invalido = (n.contains("+") && !n.equals("+")) || (n.contains("#") && (!n.equals("#") || i != niveis.length - 1));
                if (invalido || topic.length() > 1000) {
                    v.add(Violation.of("$.definition.topic", "dataset.stream.topic", "topic", topic));
                    break;
                }
            }
        }
        if (temCaminho) {
            String path = d.path("path").asString();
            if (!path.startsWith("/") || path.startsWith("//") || path.contains("://") || path.contains("{{")
                    || path.chars().anyMatch(c -> c <= ' ')) {
                v.add(Violation.of("$.definition.path", "dataset.http.path"));
            }
        }
        String format = d.path("format").isString() ? d.path("format").asString() : "json";
        if (!format.equals("json")) {
            v.add(Violation.of("$.definition.format", "enum"));
        }
        String mode = d.path("mode").isString() ? d.path("mode").asString() : "replace";
        if (!mode.equals("replace") && !mode.equals("append")) {
            v.add(Violation.of("$.definition.mode", "enum"));
        }
        if (mode.equals("append")) {
            JsonNode w = d.get("window");
            if (w == null || !w.isIntegralNumber() || w.asInt() < 1 || w.asInt() > STREAM_MAX_WINDOW) {
                v.add(Violation.of("$.definition.window", "dataset.stream.window", "max", STREAM_MAX_WINDOW));
            }
        }
        caminhos(d.get("fields"), "$.definition.fields", v);
        caminhos(d.get("attributeFields"), "$.definition.attributeFields", v);
        JsonNode tenantField = d.get("tenantField");
        if (tenantField != null && !tenantField.isNull()
                && (!tenantField.isString() || tech.integrall.archboard.core.dados.http.JsonPathLite.parse(tenantField.asString()).isEmpty())) {
            v.add(Violation.of("$.definition.tenantField", "dataset.http.json-path"));
        }
        // Escopo por mensagem (ADR-011, adendo, item 3).
        if (scope != null && scope.tenant() == TenantRule.REQUIRED && (tenantField == null || tenantField.isNull())) {
            v.add(Violation.of("$.definition.tenantField", "dataset.tenant-rule.missing"));
        }
        if (scope != null && scope.byAttribute() && scope.attribute() != null
                && !d.path("attributeFields").has(scope.attribute())) {
            v.add(Violation.of("$.definition.attributeFields", "dataset.scope.attribute-unused", "attribute", scope.attribute()));
        }
    }

    private static void caminhos(JsonNode node, String onde, List<Violation> v) {
        if (node == null || node.isNull()) {
            return;
        }
        if (!node.isObject()) {
            v.add(Violation.of(onde, "type", "expected", "object"));
            return;
        }
        node.properties().forEach(e -> {
            if (!e.getValue().isString()
                    || tech.integrall.archboard.core.dados.http.JsonPathLite.parse(e.getValue().asString()).isEmpty()) {
                v.add(Violation.of(onde + "." + e.getKey(), "dataset.http.json-path",
                        "path", e.getValue().isString() ? e.getValue().asString() : ""));
            }
        });
    }

    private static boolean known(String name, ScopeRule scope, List<ParamSpec> params) {
        if (name.equals("tenantId") || name.equals("userId")) {
            return true;
        }
        if (name.startsWith("scope.")) {
            return scope != null && scope.byAttribute() && name.equals("scope." + scope.attribute());
        }
        for (ParamSpec p : params) {
            if (p.type() == ParamType.DATE_RANGE) {
                if (name.equals(p.name() + ".inicio") || name.equals(p.name() + ".fim")) {
                    return true;
                }
            } else if (name.equals(p.name())) {
                return true;
            }
        }
        return false;
    }

    private static Integer positiveInt(JsonNode parent, String field, String path, int min, List<Violation> v) {
        JsonNode n = parent.get(field);
        if (n == null || n.isNull() || parent.isMissingNode()) {
            return null;
        }
        if (!n.isIntegralNumber() || !n.canConvertToInt()) {
            v.add(Violation.of(path, "type", "expected", "integer"));
            return null;
        }
        if (n.intValue() < min) {
            v.add(Violation.of(path, "minimum", "limit", min));
            return null;
        }
        return n.intValue();
    }

    private static String text(JsonNode doc, String field, List<Violation> v, boolean required) {
        JsonNode n = doc.get(field);
        if (n == null || !n.isString() || n.asString().isBlank()) {
            if (required) {
                v.add(Violation.of("$." + field, "required"));
            }
            return null;
        }
        return n.asString();
    }

    private static String opt(JsonNode n, String field) {
        return n.path(field).isString() ? n.path(field).asString() : null;
    }

    private static InvalidDocumentException invalid(List<Violation> v) {
        return new InvalidDocumentException(INVALID, Map.of(), v);
    }
}
