package tech.integrall.archboard.core.dados.cache;

import java.time.Duration;
import java.util.Optional;

/**
 * Cache dos resultados de dataset (RFC-001, seção 3). Padrão em memória; {@code archboard.cache.store}
 * diz qual a instalação usa. A chave sempre começa por tenant e dataset, o que permite invalidar por
 * prefixo.
 */
public interface CacheStore {

    Optional<Object> get(String key);

    void put(String key, Object value, Duration ttl);

    void invalidatePrefix(String prefix);
}
