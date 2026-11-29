package tech.integrall.archboard.core.dados;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import tech.integrall.archboard.core.dados.conexao.ConnectionStore;
import tech.integrall.archboard.core.dados.conexao.StoredConnection;

/** {@link ConnectionStore} em memória, para os testes. */
public final class InMemoryConnectionStore implements ConnectionStore {

    private final Map<String, Map<String, StoredConnection>> byTenant = new ConcurrentHashMap<>();

    @Override
    public Optional<StoredConnection> find(String tenantId, String key) {
        return Optional.ofNullable(byTenant.getOrDefault(tenantId, Map.of()).get(key));
    }

    @Override
    public List<StoredConnection> list(String tenantId) {
        return List.copyOf(new TreeMap<>(byTenant.getOrDefault(tenantId, Map.of())).values());
    }

    @Override
    public void save(String tenantId, StoredConnection connection) {
        byTenant.computeIfAbsent(tenantId, t -> new ConcurrentHashMap<>()).put(connection.key(), connection);
    }

    @Override
    public boolean delete(String tenantId, String key) {
        Map<String, StoredConnection> m = byTenant.get(tenantId);
        return m != null && m.remove(key) != null;
    }
}
