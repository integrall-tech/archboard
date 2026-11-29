package tech.integrall.archboard.core.dados.sql;

import java.util.Map;
import tech.integrall.archboard.core.erro.ArchBoardException;

/** Texto SQL de dataset recusado pelo analisador léxico (RFC-002, seção 5, invariante 2). */
public class SqlRejectedException extends ArchBoardException {

    public static final String MULTIPLE_STATEMENTS = "dataset.sql.multiple-statements";
    public static final String NOT_A_QUERY = "dataset.sql.not-a-query";
    public static final String UNTERMINATED = "dataset.sql.unterminated";
    public static final String EMPTY = "dataset.sql.empty";

    public SqlRejectedException(String code, Map<String, Object> params) {
        super(code, params);
    }
}
