package tech.integrall.archboard.core.dados.conexao;

import java.util.List;
import java.util.Optional;

/** Armazenamento das conexões de dataset do tenant (tabela {@code connection}). */
public interface ConnectionStore {

    Optional<StoredConnection> find(String tenantId, String key);

    List<StoredConnection> list(String tenantId);

    void save(String tenantId, StoredConnection connection);

    boolean delete(String tenantId, String key);
}
