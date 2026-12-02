package tech.integrall.archboard.core.dados.http;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.conexao.ConnectionKind;
import tech.integrall.archboard.core.dados.conexao.ConnectionStore;
import tech.integrall.archboard.core.dados.conexao.StoredConnection;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinition;
import tech.integrall.archboard.core.dados.execucao.DataQueryException;
import tech.integrall.archboard.core.dados.execucao.DatasetExecutor;
import tech.integrall.archboard.core.dados.execucao.DatasetQuery;
import tech.integrall.archboard.core.dados.execucao.DatasetResult;
import tech.integrall.archboard.core.dados.execucao.FieldInfo;
import tech.integrall.archboard.core.dados.execucao.ScopeBinding;
import tech.integrall.archboard.core.dados.saida.OutboundPolicy;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.seguranca.SecretCipher;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Executor de dataset {@code http} (RFC-002, seção 3.1; ADR-025). A URL base e o cabeçalho secreto vêm da
 * conexão; o dataset dá só o caminho, a query, os cabeçalhos e o corpo. Antes de cada chamada, o host passa pela
 * {@link OutboundPolicy}. O cliente não segue redirecionamento, respeita o tempo da consulta e lê no máximo
 * {@code http.max-response-size}. Nem a URL nem o corpo da API saem nos erros.
 */
public final class HttpDatasetExecutor implements DatasetExecutor {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final ConnectionStore connections;
    private final SecretCipher cipher;
    private final OutboundPolicy outbound;
    private final TenantSettings settings;
    private final HttpClient client;

    public HttpDatasetExecutor(ConnectionStore connections, SecretCipher cipher, OutboundPolicy outbound, TenantSettings settings) {
        this.connections = Objects.requireNonNull(connections, "connections");
        this.cipher = Objects.requireNonNull(cipher, "cipher");
        this.outbound = Objects.requireNonNull(outbound, "outbound");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    }

    @Override
    public DatasetResult execute(DatasetDefinition def, DatasetQuery query, Scope scope, ScopeBinding binding) {
        StoredConnection conn = connections.find(scope.tenantId(), def.connection())
                .filter(c -> c.kind() == ConnectionKind.HTTP)
                .orElseThrow(() -> new DataQueryException(DataQueryException.CONNECTION_NOT_FOUND,
                        Map.of("dataset", def.key(), "connection", String.valueOf(def.connection()))));
        JsonNode d = def.definition();
        URI uri = uri(conn.url(), HttpTemplate.renderUrl(d.path("path").asString(), query.params(), binding));
        outbound.check(scope.tenantId(), uri);

        String method = d.path("method").isString() ? d.path("method").asString() : "GET";
        HttpRequest.Builder req = HttpRequest.newBuilder(uri).timeout(query.timeout()).header("Accept", "application/json");
        d.path("headers").properties().forEach(e -> {
            // O cabeçalho secreto é o da conexão; o dataset não o substitui.
            if (conn.secretName() == null || !conn.secretName().equalsIgnoreCase(e.getKey())) {
                req.header(e.getKey(), HttpTemplate.renderText(e.getValue().asString(), query.params(), binding));
            }
        });
        if (conn.secretName() != null && conn.secret() != null) {
            req.header(conn.secretName(), cipher.decrypt(scope.tenantId(), conn.secret()));
        }
        JsonNode body = d.get("body");
        if (method.equals("POST")) {
            String json = body == null || body.isNull() ? "{}"
                    : MAPPER.writeValueAsString(HttpTemplate.renderJson(body, query.params(), binding));
            req.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(json));
        } else {
            req.GET();
        }

        long limite = settings.get(scope.tenantId(), SettingsCatalog.HTTP_MAX_RESPONSE_SIZE).bytes();
        JsonNode raiz = call(def, query, req.build(), limite);
        return rows(def, d, raiz).limitedTo(query.maxRows());
    }

    /**
     * URL base da conexão mais o caminho do dataset; o host, a porta e o esquema continuam os da conexão. Usada
     * também pelo conector WebSocket.
     */
    public static URI uri(String base, String caminho) {
        String b = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        URI baseUri = URI.create(b);
        URI uri = URI.create(b + caminho);
        if (!Objects.equals(baseUri.getHost(), uri.getHost()) || baseUri.getPort() != uri.getPort()
                || !Objects.equals(baseUri.getScheme(), uri.getScheme()) || uri.getUserInfo() != null) {
            throw new tech.integrall.archboard.core.dados.saida.OutboundException(
                    tech.integrall.archboard.core.dados.saida.OutboundException.INVALID_URL, Map.of());
        }
        return uri;
    }

    private JsonNode call(DatasetDefinition def, DatasetQuery query, HttpRequest request, long limite) {
        HttpResponse<InputStream> resp;
        try {
            resp = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (HttpTimeoutException e) {
            throw new DataQueryException(DataQueryException.TIMEOUT,
                    Map.of("dataset", def.key(), "seconds", query.timeout().toSeconds()));
        } catch (IOException e) {
            throw new HttpDataException(HttpDataException.UNREACHABLE, Map.of("dataset", def.key()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new HttpDataException(HttpDataException.UNREACHABLE, Map.of("dataset", def.key()));
        }
        try (InputStream in = resp.body()) {
            int status = resp.statusCode();
            if (status >= 300 && status < 400) {
                throw new HttpDataException(HttpDataException.REDIRECT, Map.of("dataset", def.key(), "status", status));
            }
            if (status < 200 || status >= 300) {
                throw new HttpDataException(HttpDataException.STATUS, Map.of("dataset", def.key(), "status", status));
            }
            String tipo = resp.headers().firstValue("Content-Type").orElse("").toLowerCase(Locale.ROOT);
            if (!tipo.contains("json")) {
                throw new HttpDataException(HttpDataException.NOT_JSON, Map.of("dataset", def.key()));
            }
            byte[] bytes = ler(in, limite, def);
            try {
                return MAPPER.readTree(bytes);
            } catch (JacksonException e) {
                throw new HttpDataException(HttpDataException.NOT_JSON, Map.of("dataset", def.key()));
            }
        } catch (IOException e) {
            throw new HttpDataException(HttpDataException.UNREACHABLE, Map.of("dataset", def.key()));
        }
    }

    private static byte[] ler(InputStream in, long limite, DatasetDefinition def) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        long total = 0;
        int n;
        while ((n = in.read(buf)) >= 0) {
            total += n;
            if (total > limite) {
                throw new HttpDataException(HttpDataException.TOO_LARGE, Map.of("dataset", def.key(), "bytes", limite));
            }
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    /** Itens pelo {@code resultPath} e campos pelo mapeamento; sem mapeamento, as chaves de cada item. */
    static DatasetResult rows(DatasetDefinition def, JsonNode d, JsonNode raiz) {
        JsonPathLite caminho = JsonPathLite.parse(d.path("resultPath").isString() ? d.path("resultPath").asString() : "$")
                .orElseThrow();
        List<JsonNode> itens = caminho.eval(raiz);
        if (itens.size() == 1 && itens.get(0).isArray()) {
            List<JsonNode> elementos = new ArrayList<>();
            itens.get(0).values().forEach(elementos::add);
            itens = elementos;
        }
        Map<String, JsonPathLite> campos = new LinkedHashMap<>();
        d.path("fields").properties().forEach(e -> campos.put(e.getKey(), JsonPathLite.parse(e.getValue().asString()).orElseThrow()));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (JsonNode item : itens) {
            Map<String, Object> row = new LinkedHashMap<>();
            if (campos.isEmpty()) {
                if (item.isObject()) {
                    item.properties().forEach(e -> row.put(e.getKey(), valor(e.getValue())));
                }
            } else {
                campos.forEach((nome, p) -> row.put(nome, valor(p.first(item).orElse(null))));
            }
            rows.add(row);
        }
        List<FieldInfo> fields = def.output().stream().map(f -> new FieldInfo(f.field(), f.type(), f.unit())).toList();
        if (fields.isEmpty()) {
            List<String> nomes = !campos.isEmpty() ? List.copyOf(campos.keySet())
                    : rows.isEmpty() ? List.of() : List.copyOf(rows.get(0).keySet());
            fields = nomes.stream().map(k -> new FieldInfo(k, null, null)).toList();
        }
        return new DatasetResult(fields, rows, false);
    }

    private static Object valor(JsonNode n) {
        if (n == null || n.isNull()) {
            return null;
        }
        if (n.isNumber()) {
            return n.numberValue();
        }
        if (n.isBoolean()) {
            return n.asBoolean();
        }
        if (n.isString()) {
            return n.asString();
        }
        return MAPPER.convertValue(n, Object.class);
    }
}
