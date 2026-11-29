package tech.integrall.archboard.core.dados.conexao;

import java.util.Map;
import tech.integrall.archboard.core.erro.ArchBoardException;

/** Cadastro de conexão recusado. 400. */
public class ConnectionException extends ArchBoardException {

    /** Corpo inválido. */
    public static final String INVALID = "connection.invalid";
    /** Credencial na URL: a senha vai só no campo próprio, para ser cifrada. */
    public static final String CREDENTIAL_IN_URL = "connection.url.credential";
    /** Não foi possível conectar; só o SQLSTATE sai. */
    public static final String UNREACHABLE = "connection.unreachable";
    /** Usuário do banco com privilégio de escrita (RFC-002, seção 5, invariante 3). */
    public static final String WRITE_PRIVILEGE = "connection.write-privilege";

    public ConnectionException(String code, Map<String, Object> params) {
        super(code, params);
    }
}
