package tech.integrall.archboard.exemplo;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.stereotype.Component;
import tech.integrall.archboard.core.dados.execucao.ConnectionHandle;
import tech.integrall.archboard.core.dados.execucao.ConnectionRegistry;
import tech.integrall.archboard.core.dados.sql.SqlDialect;

/**
 * O hospedeiro entrega ao ArchBoard o {@code DataSource} do próprio ERP para a conexão {@code erp}; o
 * ArchBoard não cria pool (RFC-005, {@code data.pool.*}). O isolamento por tenant vem do SQL dos datasets
 * ({@code :tenantId}) e da transação somente leitura, que o núcleo impõe.
 */
@Component
public class ErpConnectionRegistry implements ConnectionRegistry {

    public static final String ERP = "erp";

    private final DataSource dataSource;
    private volatile SqlDialect dialect;

    public ErpConnectionRegistry(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Optional<ConnectionHandle> find(String tenantId, String connectionKey) {
        if (!ERP.equals(connectionKey)) {
            return Optional.empty();
        }
        return Optional.of(new ConnectionHandle(dataSource, dialect()));
    }

    private SqlDialect dialect() {
        if (dialect == null) {
            try (Connection c = dataSource.getConnection()) {
                dialect = SqlDialect.fromProductName(c.getMetaData().getDatabaseProductName());
            } catch (SQLException e) {
                throw new IllegalStateException("ERP indisponível", e);
            }
        }
        return dialect;
    }
}
