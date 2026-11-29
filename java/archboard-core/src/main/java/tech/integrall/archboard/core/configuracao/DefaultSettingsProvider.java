package tech.integrall.archboard.core.configuracao;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import tech.integrall.archboard.core.escopo.Scope;

/**
 * {@link SettingsProvider} padrão (RFC-005, seção 5; tarefa 5.2): valor do tenant, padrão da instalação,
 * padrão do catálogo, nessa ordem, dentro do limite. Mantém cache por tenant durante
 * {@code archboard.settings.cache-ttl}; a gravação neste nó limpa o cache do tenant na hora.
 */
public final class DefaultSettingsProvider implements SettingsProvider {

    private record Cached(Map<String, Object> stored, Instant expiresAt) {
    }

    private final TenantSettingStore store;
    private final InstallationSettings installation;
    private final Duration ttl;
    private final Clock clock;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    public DefaultSettingsProvider(TenantSettingStore store, InstallationSettings installation, Clock clock) {
        this.store = store;
        this.installation = installation;
        this.ttl = installation.get(SettingsCatalog.SETTINGS_CACHE_TTL);
        this.clock = clock;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T get(String tenantId, SettingKey<T> key) {
        Object value = Optional.ofNullable(storedValues(tenantId).get(key.key()))
                .or(() -> installation.tenantDefault(key))
                .orElse(key.defaultValue());
        return (T) installation.clamp(key, value);
    }

    @Override
    public Map<String, Object> all(String tenantId) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (SettingKey<?> key : SettingsCatalog.all()) {
            if (key.level() == SettingLevel.TENANT) {
                result.put(key.key(), get(tenantId, key));
            }
        }
        return result;
    }

    @Override
    public void set(String tenantId, SettingKey<?> key, Object value, Scope actor) {
        store.save(tenantId, key.key(), SettingValues.toJson(key, value).toString(), actor.userId(), clock.instant());
        cache.remove(tenantId);
    }

    @Override
    public Optional<Object> stored(String tenantId, SettingKey<?> key) {
        return Optional.ofNullable(storedValues(tenantId).get(key.key()));
    }

    private Map<String, Object> storedValues(String tenantId) {
        Instant now = clock.instant();
        Cached cached = cache.get(tenantId);
        if (cached != null && now.isBefore(cached.expiresAt())) {
            return cached.stored();
        }
        Map<String, Object> parsed = new LinkedHashMap<>();
        store.load(tenantId).forEach((name, json) -> SettingsCatalog.find(name)
                // Chave que saiu do catálogo fica no banco, mas não vale mais.
                .filter(k -> k.level() == SettingLevel.TENANT)
                .ifPresent(k -> parsed.put(name, SettingValues.fromJson(k, SettingValues.MAPPER.readTree(json)))));
        Map<String, Object> frozen = Map.copyOf(parsed);
        if (!ttl.isZero()) {
            cache.put(tenantId, new Cached(frozen, now.plus(ttl)));
        }
        return frozen;
    }
}
