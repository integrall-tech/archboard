package tech.integrall.archboard.core.configuracao;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/** {@link TenantSettingStore} em memória, para os testes; conta as leituras para provar o cache. */
public final class InMemoryTenantSettingStore implements TenantSettingStore {

    private final Map<String, Map<String, String>> byTenant = new LinkedHashMap<>();
    private final AtomicInteger loads = new AtomicInteger();

    @Override
    public synchronized Map<String, String> load(String tenantId) {
        loads.incrementAndGet();
        return Map.copyOf(byTenant.getOrDefault(tenantId, Map.of()));
    }

    @Override
    public synchronized void save(String tenantId, String key, String valueJson, String actor, Instant at) {
        byTenant.computeIfAbsent(tenantId, t -> new LinkedHashMap<>()).put(key, valueJson);
    }

    /** Grava direto, como outro nó faria. */
    public synchronized void saveBehindTheCache(String tenantId, String key, String valueJson) {
        save(tenantId, key, valueJson, "outro-no", Instant.EPOCH);
    }

    public int loads() {
        return loads.get();
    }
}
