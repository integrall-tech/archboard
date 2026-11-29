package tech.integrall.archboard.core.dados.execucao;

import javax.sql.DataSource;
import tech.integrall.archboard.core.dados.sql.SqlDialect;

/**
 * Conexão de dataset {@code sql} pronta para uso.
 *
 * @param dataSource origem das conexões; do hospedeiro ou de um pool do ArchBoard
 * @param dialect    dialeto, dos metadados da conexão
 */
public record ConnectionHandle(DataSource dataSource, SqlDialect dialect) {
}
