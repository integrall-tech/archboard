package tech.integrall.archboard.core.dados.execucao;

import java.util.Optional;

/**
 * Conexões dos datasets {@code sql} por tenant (RFC-001, seção 3). A implementação padrão lê a tabela
 * {@code connection} e mantém um pool por conexão; o hospedeiro pode devolver um {@code DataSource}
 * próprio, e nesse caso o ArchBoard não cria pool.
 */
public interface ConnectionRegistry {

    Optional<ConnectionHandle> find(String tenantId, String connectionKey);
}
