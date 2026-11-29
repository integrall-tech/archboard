package tech.integrall.archboard.core.dados.conexao;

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
 * Cadastro das conexões de dataset {@code sql} (RFC-002, seção 5; tarefas 4.8 e 4.11).
 *
 * <p>Ao gravar: a URL não traz credencial; a senha é cifrada pelo {@link SecretCipher} e, sem chave,
 * recusada; o núcleo conecta para conferir e, em PostgreSQL com {@code data.require-readonly-user}
 * ligado, recusa o usuário que tenha privilégio de escrita. Nada é criado no banco do cliente.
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

    /**
     * @param changeListeners avisados com (tenant, chave) quando uma conexão muda, como o pool
     */
    public ConnectionService(ConnectionStore store, SecretCipher cipher, ConnectionProbe probe,
                             PermissionEvaluator permissions, TenantSettings settings, AuditSink audit, Clock clock,
                             List<BiConsumer<String, String>> changeListeners) {
        this.store = Objects.requireNonNull(store, "store");
        this.cipher = Objects.requireNonNull(cipher, "cipher");
        this.probe = Objects.requireNonNull(probe, "probe");
        this.permissions = Objects.requireNonNull(permissions, "permissions");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.changeListeners = List.copyOf(changeListeners);
    }

    /** Corpo: {@code {"key", "type": "sql", "jdbcUrl", "username", "password"}}. */
    public ConnectionView save(Scope scope, JsonNode body) {
        require(scope, Action.MANAGE_DATASETS);
        String key = text(body, "key");
        String jdbcUrl = text(body, "jdbcUrl");
        String username = text(body, "username");
        String type = body.path("type").asString("sql");
        if (!"sql".equals(type) || !key.matches("[a-z0-9][a-z0-9_.-]{0,99}") || !jdbcUrl.startsWith("jdbc:")) {
            throw new ConnectionException(ConnectionException.INVALID, Map.of("key", key));
        }
        if (jdbcUrl.toLowerCase(Locale.ROOT).contains("password=")) {
            throw new ConnectionException(ConnectionException.CREDENTIAL_IN_URL, Map.of("key", key));
        }
        String password = body.path("password").isString() ? body.path("password").asString() : null;
        Optional<StoredConnection> existing = store.find(scope.tenantId(), key);
        EncryptedSecret secret;
        if (password != null) {
            if (!cipher.available()) {
                throw new SecretUnavailableException(SecretUnavailableException.CIPHER_UNAVAILABLE, Map.of());
            }
            secret = cipher.encrypt(scope.tenantId(), password);
        } else {
            secret = existing.map(StoredConnection::secret).orElse(null);
            password = secret == null ? null : cipher.decrypt(scope.tenantId(), secret);
        }

        SqlDialect dialect = verify(scope, key, jdbcUrl, username, password);
        StoredConnection saved = new StoredConnection(key, jdbcUrl, username, secret, clock.instant(), scope.userId());
        store.save(scope.tenantId(), saved);
        changeListeners.forEach(l -> l.accept(scope.tenantId(), key));

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("key", key);
        details.put("dialect", dialect.name());
        audit.record(new AuditEvent(existing.isPresent() ? "connection.updated" : "connection.created",
                scope.tenantId(), scope.userId(), clock.instant(), RESOURCE, key, details));
        return view(saved, dialect);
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
        return new ConnectionView(c.key(), "sql", c.jdbcUrl(), c.username(), c.secret() != null,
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
