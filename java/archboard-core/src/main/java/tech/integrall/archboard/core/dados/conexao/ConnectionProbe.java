package tech.integrall.archboard.core.dados.conexao;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/** Abre uma conexão para conferir o cadastro. O padrão usa o {@link DriverManager} do JDK. */
@FunctionalInterface
public interface ConnectionProbe {

    Connection open(String jdbcUrl, String username, String password) throws SQLException;

    static ConnectionProbe driverManager() {
        return DriverManager::getConnection;
    }
}
