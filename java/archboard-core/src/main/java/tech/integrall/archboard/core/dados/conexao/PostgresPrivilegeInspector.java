package tech.integrall.archboard.core.dados.conexao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/**
 * Procura privilégio de escrita do usuário de uma conexão PostgreSQL, só consultando o catálogo: nenhum
 * objeto é criado no banco do cliente (RFC-002, seção 5, invariante 3). Acha superusuário, {@code CREATE}
 * em schema e {@code INSERT}, {@code UPDATE} ou {@code DELETE} em tabela, visão ou tabela estrangeira.
 */
public final class PostgresPrivilegeInspector {

    private static final String SUPERUSER = "select rolsuper from pg_roles where rolname = current_user";

    private static final String CREATE_ON_SCHEMA = "select n.nspname from pg_namespace n"
            + " where has_schema_privilege(n.oid, 'CREATE')"
            + " and n.nspname not like 'pg\\_%' and n.nspname <> 'information_schema'"
            + " order by 1 limit 1";

    private static final String TABLE_WRITE = "select n.nspname || '.' || c.relname,"
            + " case when has_table_privilege(c.oid, 'INSERT') then 'INSERT'"
            + "      when has_table_privilege(c.oid, 'UPDATE') then 'UPDATE' else 'DELETE' end"
            + " from pg_class c join pg_namespace n on n.oid = c.relnamespace"
            + " where c.relkind in ('r', 'p', 'v', 'm', 'f')"
            + " and n.nspname not like 'pg\\_%' and n.nspname <> 'information_schema'"
            + " and (has_table_privilege(c.oid, 'INSERT') or has_table_privilege(c.oid, 'UPDATE')"
            + "      or has_table_privilege(c.oid, 'DELETE'))"
            + " order by 1 limit 1";

    private PostgresPrivilegeInspector() {
    }

    /** O primeiro privilégio de escrita encontrado, como {@code INSERT em public.pedido}, ou vazio. */
    public static Optional<String> writePrivilege(Connection c) throws SQLException {
        try (PreparedStatement s = c.prepareStatement(SUPERUSER); ResultSet rs = s.executeQuery()) {
            if (rs.next() && rs.getBoolean(1)) {
                return Optional.of("SUPERUSER");
            }
        }
        try (PreparedStatement s = c.prepareStatement(CREATE_ON_SCHEMA); ResultSet rs = s.executeQuery()) {
            if (rs.next()) {
                return Optional.of("CREATE " + rs.getString(1));
            }
        }
        try (PreparedStatement s = c.prepareStatement(TABLE_WRITE); ResultSet rs = s.executeQuery()) {
            if (rs.next()) {
                return Optional.of(rs.getString(2) + " " + rs.getString(1));
            }
        }
        return Optional.empty();
    }
}
