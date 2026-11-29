package tech.integrall.archboard.core.dados.sql;

import java.util.Locale;

/**
 * Regras léxicas de um banco, parâmetro do analisador (ADR-016, item 6). O dialeto vem dos metadados da
 * conexão: PostgreSQL é o primeiro; os demais usam o ANSI até que um específico seja necessário.
 */
public enum SqlDialect {

    /** Literais {@code E'...'} com barra invertida, dollar-quoting e comentário de bloco aninhado. */
    POSTGRESQL(true, true, true),
    /** SQL padrão: aspas simples com {@code ''}, identificador entre aspas duplas, comentários simples. */
    ANSI(false, false, false);

    private final boolean escapeStrings;
    private final boolean dollarQuoting;
    private final boolean nestedBlockComments;

    SqlDialect(boolean escapeStrings, boolean dollarQuoting, boolean nestedBlockComments) {
        this.escapeStrings = escapeStrings;
        this.dollarQuoting = dollarQuoting;
        this.nestedBlockComments = nestedBlockComments;
    }

    boolean escapeStrings() {
        return escapeStrings;
    }

    boolean dollarQuoting() {
        return dollarQuoting;
    }

    boolean nestedBlockComments() {
        return nestedBlockComments;
    }

    /** Pelo nome do produto informado pelo driver JDBC ({@code DatabaseMetaData#getDatabaseProductName}). */
    public static SqlDialect fromProductName(String productName) {
        return productName != null && productName.toLowerCase(Locale.ROOT).contains("postgresql") ? POSTGRESQL : ANSI;
    }
}
