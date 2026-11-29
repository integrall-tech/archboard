package tech.integrall.archboard.core.dados.execucao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinition;
import tech.integrall.archboard.core.dados.definicao.OutputField;
import tech.integrall.archboard.core.dados.sql.NamedParameter;
import tech.integrall.archboard.core.dados.sql.ParsedSql;
import tech.integrall.archboard.core.dados.sql.SqlDialect;
import tech.integrall.archboard.core.dados.sql.SqlLexer;
import tech.integrall.archboard.core.escopo.Scope;

/**
 * Executor de dataset {@code sql} (RFC-002; ADR-007; tarefas 4.2 e 4.5).
 *
 * <ul>
 *   <li>o texto passa de novo pelo analisador léxico, agora com o dialeto real da conexão;</li>
 *   <li>cada parâmetro nomeado vira {@code ?} com bind; valor nulo vira a constante {@code NULL}, que não
 *       carrega dado do usuário e evita o erro de tipo indeterminado do PostgreSQL;</li>
 *   <li>lista de escopo: em PostgreSQL, um array ({@code = any(:scope.carteira)}); nos demais, {@code ?}
 *       repetido até {@code archboard.data.max-list-size}; lista vazia não executa e devolve zero linhas;</li>
 *   <li>toda execução roda em transação somente leitura, desfeita no fim; em PostgreSQL, a transação
 *       recebe {@code app.tenant_id} e {@code app.user_id} para políticas de RLS (ADR-007, item 6);</li>
 *   <li>tempo pelo {@code setQueryTimeout}; linhas lidas até o limite mais uma, para saber se cortou.</li>
 * </ul>
 */
public final class SqlDatasetExecutor implements DatasetExecutor {

    private static final String PG_QUERY_CANCELED = "57014";

    private final ConnectionRegistry connections;
    private final int maxListSize;

    public SqlDatasetExecutor(ConnectionRegistry connections, int maxListSize) {
        this.connections = connections;
        this.maxListSize = maxListSize;
    }

    @Override
    public DatasetResult execute(DatasetDefinition def, DatasetQuery query, Scope scope, ScopeBinding binding) {
        ConnectionHandle handle = connections.find(binding.tenantId(), def.connection())
                .orElseThrow(() -> new DataQueryException(DataQueryException.CONNECTION_NOT_FOUND,
                        Map.of("connection", def.connection())));
        ParsedSql parsed = SqlLexer.parse(def.sql(), handle.dialect());

        Bound bound = bind(parsed, query, binding, handle.dialect());
        if (bound == null) {
            return new DatasetResult(fields(def, null), List.of(), false);
        }
        try (Connection c = handle.dataSource().getConnection()) {
            boolean autoCommit = c.getAutoCommit();
            boolean readOnly = c.isReadOnly();
            try {
                c.setAutoCommit(false);
                c.setReadOnly(true);
                if (handle.dialect() == SqlDialect.POSTGRESQL) {
                    try (Statement s = c.createStatement()) {
                        s.execute("set transaction read only");
                    }
                    try (PreparedStatement s = c.prepareStatement(
                            "select set_config('app.tenant_id', ?, true), set_config('app.user_id', ?, true)")) {
                        s.setString(1, binding.tenantId());
                        s.setString(2, binding.userId());
                        s.execute();
                    }
                }
                try (PreparedStatement ps = c.prepareStatement(bound.sql())) {
                    ps.setQueryTimeout((int) Math.max(1, query.timeout().toSeconds()));
                    ps.setMaxRows(query.maxRows() + 1);
                    for (int i = 0; i < bound.values().size(); i++) {
                        setValue(c, ps, i + 1, bound.values().get(i), handle.dialect());
                    }
                    try (ResultSet rs = ps.executeQuery()) {
                        return read(def, rs, query.maxRows());
                    }
                }
            } finally {
                c.rollback();
                c.setReadOnly(readOnly);
                c.setAutoCommit(autoCommit);
            }
        } catch (SQLTimeoutException e) {
            throw timeout(query);
        } catch (SQLException e) {
            if (PG_QUERY_CANCELED.equals(e.getSQLState())) {
                throw timeout(query);
            }
            // Nem o texto da consulta nem a mensagem do banco saem daqui: só o SQLSTATE.
            throw new DataQueryException(DataQueryException.FAILED,
                    Map.of("dataset", def.key(), "sqlState", e.getSQLState() == null ? "" : e.getSQLState()));
        }
    }

    private record Bound(String sql, List<Object> values) {
    }

    /** Texto com {@code ?} e os valores na ordem; {@code null} quando uma lista de escopo vazia zera o resultado. */
    private Bound bind(ParsedSql parsed, DatasetQuery query, ScopeBinding binding, SqlDialect dialect) {
        StringBuilder sql = new StringBuilder();
        List<Object> values = new ArrayList<>();
        String text = parsed.text();
        int last = 0;
        for (NamedParameter p : parsed.parameters()) {
            sql.append(text, last, p.start());
            last = p.end();
            Object value = valueOf(p.name(), query, binding);
            boolean scopeList = p.name().startsWith("scope.") && value instanceof Collection<?>;
            if (value == null) {
                sql.append("NULL");
            } else if (value instanceof Collection<?> list) {
                if (list.isEmpty() && scopeList) {
                    return null;
                }
                if (scopeList && list.size() > maxListSize && dialect != SqlDialect.POSTGRESQL) {
                    throw new DataQueryException(DataQueryException.SCOPE_LIST_TOO_LARGE,
                            Map.of("size", list.size(), "limit", maxListSize));
                }
                if (dialect == SqlDialect.POSTGRESQL) {
                    sql.append('?');
                    values.add(new ArrayValue(List.copyOf(list)));
                } else if (list.isEmpty()) {
                    sql.append("NULL");
                } else {
                    sql.append(String.join(", ", java.util.Collections.nCopies(list.size(), "?")));
                    values.addAll(list);
                }
            } else {
                sql.append('?');
                values.add(value);
            }
        }
        sql.append(text.substring(last));
        return new Bound(sql.toString(), values);
    }

    private static Object valueOf(String name, DatasetQuery query, ScopeBinding binding) {
        if (name.equals("tenantId")) {
            return binding.tenantId();
        }
        if (name.equals("userId")) {
            return binding.userId();
        }
        if (name.startsWith("scope.")) {
            return binding.attributeValue();
        }
        int dot = name.indexOf('.');
        if (dot > 0) {
            Object range = query.params().get(name.substring(0, dot));
            if (range instanceof DateRange r) {
                return name.endsWith(".inicio") ? r.inicio() : r.fim();
            }
            return null;
        }
        return query.params().get(name);
    }

    private record ArrayValue(List<?> items) {
    }

    private static void setValue(Connection c, PreparedStatement ps, int index, Object value, SqlDialect dialect)
            throws SQLException {
        if (value instanceof ArrayValue array) {
            boolean numeric = !array.items().isEmpty() && array.items().stream().allMatch(o -> o instanceof Integer || o instanceof Long);
            Object[] items = numeric ? array.items().stream().map(o -> ((Number) o).longValue()).toArray()
                    : array.items().stream().map(String::valueOf).toArray();
            ps.setArray(index, c.createArrayOf(numeric ? "int8" : "text", items));
        } else if (value instanceof Integer || value instanceof Long) {
            ps.setLong(index, ((Number) value).longValue());
        } else if (value instanceof BigDecimal d) {
            ps.setBigDecimal(index, d);
        } else if (value instanceof Boolean b) {
            ps.setBoolean(index, b);
        } else if (value instanceof LocalDate d) {
            ps.setDate(index, java.sql.Date.valueOf(d));
        } else if (value instanceof String s) {
            ps.setString(index, s);
        } else {
            ps.setObject(index, value, Types.OTHER);
        }
    }

    private static DatasetResult read(DatasetDefinition def, ResultSet rs, int maxRows) throws SQLException {
        ResultSetMetaData md = rs.getMetaData();
        List<Map<String, Object>> rows = new ArrayList<>();
        while (rs.next()) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (int i = 1; i <= md.getColumnCount(); i++) {
                row.put(md.getColumnLabel(i), normalize(rs.getObject(i)));
            }
            rows.add(row);
        }
        return new DatasetResult(fields(def, md), rows, false).limitedTo(maxRows);
    }

    /** Campos declarados pelo dataset; sem declaração, os da consulta. */
    static List<FieldInfo> fields(DatasetDefinition def, ResultSetMetaData md) {
        if (!def.output().isEmpty() || md == null) {
            return def.output().stream().map(SqlDatasetExecutor::field).toList();
        }
        try {
            List<FieldInfo> fields = new ArrayList<>();
            for (int i = 1; i <= md.getColumnCount(); i++) {
                fields.add(new FieldInfo(md.getColumnLabel(i), typeOf(md.getColumnType(i)), null));
            }
            return fields;
        } catch (SQLException e) {
            return List.of();
        }
    }

    static FieldInfo field(OutputField f) {
        return new FieldInfo(f.field(), f.type(), f.unit());
    }

    private static String typeOf(int sqlType) {
        return switch (sqlType) {
            case Types.INTEGER, Types.BIGINT, Types.SMALLINT, Types.TINYINT, Types.NUMERIC, Types.DECIMAL,
                 Types.REAL, Types.FLOAT, Types.DOUBLE -> "number";
            case Types.BOOLEAN, Types.BIT -> "boolean";
            case Types.DATE -> "date";
            case Types.TIMESTAMP, Types.TIMESTAMP_WITH_TIMEZONE -> "datetime";
            default -> "string";
        };
    }

    /** Valor que vira JSON sem surpresa: número como número, data como texto ISO. */
    private static Object normalize(Object v) {
        if (v == null || v instanceof Number || v instanceof Boolean || v instanceof String) {
            return v;
        }
        if (v instanceof java.sql.Date d) {
            return d.toLocalDate().toString();
        }
        if (v instanceof java.sql.Timestamp t) {
            return t.toInstant().toString();
        }
        if (v instanceof java.time.temporal.TemporalAccessor) {
            return v.toString();
        }
        return v.toString();
    }

    private static DataQueryException timeout(DatasetQuery query) {
        return new DataQueryException(DataQueryException.TIMEOUT,
                Map.of("dataset", query.datasetKey(), "seconds", query.timeout().toSeconds()));
    }
}
