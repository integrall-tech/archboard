package tech.integrall.archboard.core.dados.conexao;

import java.net.URI;
import java.net.URISyntaxException;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.saida.HostResolver;
import tech.integrall.archboard.core.dados.saida.OutboundException;
import tech.integrall.archboard.core.dados.saida.OutboundPolicy;
import tech.integrall.archboard.core.dados.sql.SqlDialect;
import tech.integrall.archboard.core.erro.NotFoundException;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.permissao.Action;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.ResourceRef;
import tech.integrall.archboard.core.permissao.ResourceType;
import tech.integrall.archboard.core.seguranca.EncryptedSecret;
import tech.integrall.archboard.core.seguranca.SecretCipher;
import tech.integrall.archboard.core.seguranca.SecretUnavailableException;
import tools.jackson.databind.JsonNode;

/**
 * Cadastro das conexões de dataset (RFC-002, seção 5; ADR-025, item 3): JDBC, HTTP, WebSocket e MQTT.
 *
 * <p>Ao gravar: a URL não traz credencial; o segredo (senha ou valor do cabeçalho) é cifrado pelo
 * {@link SecretCipher} e, sem chave, recusado. JDBC: o núcleo conecta para conferir e, em PostgreSQL com
 * {@code data.require-readonly-user} ligado, recusa o usuário que tenha privilégio de escrita; nada é criado no
 * banco do cliente. HTTP, WebSocket e MQTT: o host passa pela {@link OutboundPolicy} (hosts permitidos e
 * endereços privados), sem conectar.
 */
public final class ConnectionService {

    private static final String RESOURCE = "connection";

    private final ConnectionStore store;
    private final SecretCipher cipher;
    private final ConnectionProbe probe;
    private final PermissionEvaluator permissions;
    private final TenantSettings settings;
    private final AuditSink audit;
    private final Clock clock;
    private final List<BiConsumer<String, String>> changeListeners;
    private final OutboundPolicy outbound;

    /**
     * @param changeListeners avisados com (tenant, chave) quando uma conexão muda, como o pool
     */
    public ConnectionService(ConnectionStore store, SecretCipher cipher, ConnectionProbe probe,
                             PermissionEvaluator permissions, TenantSettings settings, AuditSink audit, Clock clock,
                             List<BiConsumer<String, String>> changeListeners) {
        this(store, cipher, probe, permissions, settings, audit, clock, changeListeners,
                new OutboundPolicy(settings, HostResolver.SYSTEM));
    }

    /**
     * @param outbound política das conexões de saída (ADR-025)
     */
    public ConnectionService(ConnectionStore store, SecretCipher cipher, ConnectionProbe probe,
                             PermissionEvaluator permissions, TenantSettings settings, AuditSink audit, Clock clock,
                             List<BiConsumer<String, String>> changeListeners, OutboundPolicy outbound) {
        this.store = Objects.requireNonNull(store, "store");
        this.cipher = Objects.requireNonNull(cipher, "cipher");
        this.probe = Objects.requireNonNull(probe, "probe");
        this.permissions = Objects.requireNonNull(permissions, "permissions");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.changeListeners = List.copyOf(changeListeners);
        this.outbound = Objects.requireNonNull(outbound, "outbound");
    }

    /**
     * Corpo: {@code {"key", "kind", "url", "username", "secretName", "secret"}}. {@code kind} é {@code jdbc}
     * (padrão), {@code http}, {@code websocket} ou {@code mqtt}. O corpo antigo, {@code {"type": "sql",
     * "jdbcUrl", "username", "password"}}, continua aceito para JDBC. Sem {@code secret}, o segredo gravado fica.
     */
    public ConnectionView save(Scope scope, JsonNode body) {
        require(scope, Action.MANAGE_DATASETS);
        String key = text(body, "key");
        ConnectionKind kind = kindOf(body);
        String url = body.has("url") ? text(body, "url") : kind == ConnectionKind.JDBC ? text(body, "jdbcUrl") : text(body, "url");
        if (!key.matches("[a-z0-9][a-z0-9_.-]{0,99}")) {
            throw new ConnectionException(ConnectionException.INVALID, Map.of("field", "key"));
        }
        String username = optionalText(body, "username");
        String secretName = kind.secretHeader() ? optionalText(body, "secretName") : null;
        String plain = body.path("secret").isString() ? body.path("secret").asString()
                : body.path("password").isString() ? body.path("password").asString() : null;
        if (kind == ConnectionKind.JDBC) {
            if (!url.startsWith("jdbc:") || username == null) {
                throw new ConnectionException(ConnectionException.INVALID, Map.of("field", username == null ? "username" : "url"));
            }
            if (url.toLowerCase(Locale.ROOT).contains("password=")) {
                throw new ConnectionException(ConnectionException.CREDENTIAL_IN_URL, Map.of("key", key));
            }
        } else {
            checkOutboundUrl(scope, kind, url);
            if (secretName != null && !secretName.matches("[A-Za-z0-9-]{1,100}")) {
                throw new ConnectionException(ConnectionException.INVALID, Map.of("field", "secretName"));
            }
            if (kind.secretHeader() && plain != null && secretName == null) {
                throw new ConnectionException(ConnectionException.INVALID, Map.of("field", "secretName"));
            }
        }

        Optional<StoredConnection> existing = store.find(scope.tenantId(), key);
        EncryptedSecret secret;
        if (plain != null) {
            if (!cipher.available()) {
                throw new SecretUnavailableException(SecretUnavailableException.CIPHER_UNAVAILABLE, Map.of());
            }
            secret = cipher.encrypt(scope.tenantId(), plain);
        } else {
            // O segredo gravado só vale para o mesmo tipo de conexão.
            secret = existing.filter(c -> c.kind() == kind).map(StoredConnection::secret).orElse(null);
        }

        SqlDialect dialect = null;
        if (kind == ConnectionKind.JDBC) {
            String password = plain != null ? plain : secret == null ? null : cipher.decrypt(scope.tenantId(), secret);
            dialect = verify(scope, key, url, username, password);
        }
        StoredConnection saved = new StoredConnection(key, kind, url, username, secretName, secret, clock.instant(), scope.userId());
        store.save(scope.tenantId(), saved);
        changeListeners.forEach(l -> l.accept(scope.tenantId(), key));

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("key", key);
        details.put("kind", kind.value());
        if (dialect != null) {
            details.put("dialect", dialect.name());
        }
        audit.record(new AuditEvent(existing.isPresent() ? "connection.updated" : "connection.created",
                scope.tenantId(), scope.userId(), clock.instant(), RESOURCE, key, details));
        return view(saved, dialect);
    }

    /** URL de conexão de saída: esquema do tipo, host, sem credencial, e o host pela política (ADR-025). */
    private void checkOutboundUrl(Scope scope, ConnectionKind kind, String url) {
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            throw new OutboundException(OutboundException.INVALID_URL, Map.of());
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!kind.schemes().contains(scheme) || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new OutboundException(OutboundException.INVALID_URL, Map.of());
        }
        outbound.check(scope.tenantId(), uri);
    }

    private static ConnectionKind kindOf(JsonNode body) {
        if (body == null) {
            throw new ConnectionException(ConnectionException.INVALID, Map.of("field", "kind"));
        }
        if (body.has("kind")) {
            return ConnectionKind.of(body.path("kind").asString(""))
                    .orElseThrow(() -> new ConnectionException(ConnectionException.INVALID, Map.of("field", "kind")));
        }
        String legacy = body.path("type").asString("sql");
        if (!"sql".equals(legacy)) {
            throw new ConnectionException(ConnectionException.INVALID, Map.of("field", "type"));
        }
        return ConnectionKind.JDBC;
    }

    private static String optionalText(JsonNode body, String field) {
        JsonNode n = body.path(field);
        return n.isString() && !n.asString().isBlank() ? n.asString() : null;
    }

    public List<ConnectionView> list(Scope scope) {
        require(scope, Action.VIEW);
        return store.list(scope.tenantId()).stream().map(c -> view(c, null)).toList();
    }

    public ConnectionView get(Scope scope, String key) {
        require(scope, Action.VIEW);
        return store.find(scope.tenantId(), key).map(c -> view(c, null))
                .orElseThrow(() -> new NotFoundException(RESOURCE, key));
    }

    public void delete(Scope scope, String key) {
        require(scope, Action.MANAGE_DATASETS);
        if (!store.delete(scope.tenantId(), key)) {
            throw new NotFoundException(RESOURCE, key);
        }
        changeListeners.forEach(l -> l.accept(scope.tenantId(), key));
        audit.record(new AuditEvent("connection.deleted", scope.tenantId(), scope.userId(), clock.instant(),
                RESOURCE, key, Map.of("key", key)));
    }

    private SqlDialect verify(Scope scope, String key, String url, String user, String password) {
        try (Connection c = probe.open(url, user, password)) {
            SqlDialect dialect = SqlDialect.fromProductName(c.getMetaData().getDatabaseProductName());
            if (dialect == SqlDialect.POSTGRESQL
                    && settings.get(scope.tenantId(), SettingsCatalog.DATA_REQUIRE_READONLY_USER)) {
                Optional<String> privilege = PostgresPrivilegeInspector.writePrivilege(c);
                if (privilege.isPresent()) {
                    throw new ConnectionException(ConnectionException.WRITE_PRIVILEGE,
                            Map.of("key", key, "privilege", privilege.get()));
                }
            }
            return dialect;
        } catch (SQLException e) {
            throw new ConnectionException(ConnectionException.UNREACHABLE,
                    Map.of("key", key, "sqlState", e.getSQLState() == null ? "" : e.getSQLState()));
        }
    }

    private static ConnectionView view(StoredConnection c, SqlDialect dialect) {
        return new ConnectionView(c.key(), c.kind().value(), c.url(), c.username(), c.secretName(), c.secret() != null,
                dialect == null ? null : dialect.name(), c.updatedAt(), c.updatedBy());
    }

    private static String text(JsonNode body, String field) {
        if (body == null || !body.path(field).isString() || body.path(field).asString().isBlank()) {
            throw new ConnectionException(ConnectionException.INVALID, Map.of("field", field));
        }
        return body.path(field).asString();
    }

    private void require(Scope scope, Action action) {
        if (!permissions.can(scope, action, ResourceRef.collection(ResourceType.CONNECTION))) {
            throw new PermissionDeniedException(action.name(), ResourceType.CONNECTION.name());
        }
    }
}
