package tech.integrall.archboard.jpa;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import tech.integrall.archboard.core.dados.conexao.ConnectionStore;
import tech.integrall.archboard.core.dados.conexao.StoredConnection;
import tech.integrall.archboard.core.dados.execucao.ConnectionHandle;
import tech.integrall.archboard.core.dados.execucao.ConnectionRegistry;
import tech.integrall.archboard.core.dados.execucao.DataQueryException;
import tech.integrall.archboard.core.dados.sql.SqlDialect;
import tech.integrall.archboard.core.seguranca.SecretCipher;

/**
 * {@link ConnectionRegistry} padrão: um pool HikariCP por conexão cadastrada, criado na primeira
 * consulta, com {@code archboard.data.pool.max-size} e {@code archboard.data.pool.idle-timeout}
 * (RFC-005; tarefa 4.12). A conexão alterada ou excluída perde o pool na hora.
 */
public final class PooledConnectionRegistry implements ConnectionRegistry, AutoCloseable {

    private record Key(String tenantId, String connectionKey) {
    }

    private final ConnectionStore store;
    private final SecretCipher cipher;
    private final int maxSize;
    private final Duration idleTimeout;
    private final Map<Key, ConnectionHandle> pools = new ConcurrentHashMap<>();

    public PooledConnectionRegistry(ConnectionStore store, SecretCipher cipher, int maxSize, Duration idleTimeout) {
        this.store = store;
        this.cipher = cipher;
        this.maxSize = maxSize;
        this.idleTimeout = idleTimeout;
    }

    @Override
    public Optional<ConnectionHandle> find(String tenantId, String connectionKey) {
        Key key = new Key(tenantId, connectionKey);
        ConnectionHandle existing = pools.get(key);
        if (existing != null) {
            return Optional.of(existing);
        }
        // Só conexões JDBC viram pool: as de saída (HTTP, WebSocket, MQTT) não servem a dataset sql (ADR-025).
        Optional<StoredConnection> stored = store.find(tenantId, connectionKey)
                .filter(c -> c.kind() == tech.integrall.archboard.core.dados.conexao.ConnectionKind.JDBC);
        if (stored.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(pools.computeIfAbsent(key, k -> open(tenantId, stored.get())));
    }

    /** Fecha o pool de uma conexão alterada ou excluída. */
    public void evict(String tenantId, String connectionKey) {
        ConnectionHandle handle = pools.remove(new Key(tenantId, connectionKey));
        if (handle != null && handle.dataSource() instanceof HikariDataSource ds) {
            ds.close();
        }
    }

    private ConnectionHandle open(String tenantId, StoredConnection c) {
        HikariConfig config = new HikariConfig();
        config.setPoolName("archboard-" + tenantId + "-" + c.key());
        config.setJdbcUrl(c.url());
        config.setUsername(c.username());
        if (c.secret() != null) {
            config.setPassword(cipher.decrypt(tenantId, c.secret()));
        }
        config.setMaximumPoolSize(maxSize);
        config.setMinimumIdle(0);
        config.setIdleTimeout(Math.max(10_000L, idleTimeout.toMillis()));
        config.setReadOnly(true);
        config.setAutoCommit(false);
        HikariDataSource ds = new HikariDataSource(config);
        try (Connection probe = ds.getConnection()) {
            return new ConnectionHandle(ds, SqlDialect.fromProductName(probe.getMetaData().getDatabaseProductName()));
        } catch (SQLException e) {
            ds.close();
            throw new DataQueryException(DataQueryException.FAILED,
                    Map.of("connection", c.key(), "sqlState", e.getSQLState() == null ? "" : e.getSQLState()));
        }
    }

    @Override
    public void close() {
        pools.keySet().forEach(k -> evict(k.tenantId(), k.connectionKey()));
    }
}
