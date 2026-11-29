package tech.integrall.archboard.core.dados.catalogo;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Armazenamento das definições de dataset, como JSON (RFC-001, seção 8). Datasets de tenant ficam na
 * tabela {@code dataset}, com {@code tenant_id}; os da plataforma, em {@code platform_dataset}, sem
 * tenant (constituição, invariante de segurança 1).
 */
public interface DatasetStore {

    Optional<String> find(String tenantId, String key);

    List<String> list(String tenantId);

    void save(String tenantId, String key, String definitionJson, String actor, Instant at);

    boolean delete(String tenantId, String key);

    Optional<String> findPlatform(String key);

    List<String> listPlatform();

    void savePlatform(String key, String definitionJson, String actor, Instant at);

    boolean deletePlatform(String key);
}
