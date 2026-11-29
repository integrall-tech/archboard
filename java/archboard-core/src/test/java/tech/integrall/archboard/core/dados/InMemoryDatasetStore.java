package tech.integrall.archboard.core.dados;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import tech.integrall.archboard.core.dados.catalogo.DatasetStore;

/** {@link DatasetStore} em memória, para os testes do núcleo. */
public final class InMemoryDatasetStore implements DatasetStore {

    private final Map<String, Map<String, String>> tenants = new ConcurrentHashMap<>();
    private final Map<String, String> platform = new ConcurrentHashMap<>();

    @Override
    public Optional<String> find(String tenantId, String key) {
        return Optional.ofNullable(tenants.getOrDefault(tenantId, Map.of()).get(key));
    }

    @Override
    public List<String> list(String tenantId) {
        return List.copyOf(new TreeMap<>(tenants.getOrDefault(tenantId, Map.of())).values());
    }

    @Override
    public void save(String tenantId, String key, String json, String actor, Instant at) {
        tenants.computeIfAbsent(tenantId, t -> new ConcurrentHashMap<>()).put(key, json);
    }

    @Override
    public boolean delete(String tenantId, String key) {
        Map<String, String> m = tenants.get(tenantId);
        return m != null && m.remove(key) != null;
    }

    @Override
    public Optional<String> findPlatform(String key) {
        return Optional.ofNullable(platform.get(key));
    }

    @Override
    public List<String> listPlatform() {
        return List.copyOf(new TreeMap<>(platform).values());
    }

    @Override
    public void savePlatform(String key, String json, String actor, Instant at) {
        platform.put(key, json);
    }

    @Override
    public boolean deletePlatform(String key) {
        return platform.remove(key) != null;
    }
}
