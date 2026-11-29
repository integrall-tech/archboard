package tech.integrall.archboard.core.dados.sql;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Analisador léxico próprio do SQL de dataset (ADR-016, item 5; RFC-002, seção 5). Não é parser:
 * reconhece literais de texto, identificadores entre aspas, dollar-quoting e comentários de linha e de
 * bloco, para achar o que está fora deles. Com isso:
 * <ul>
 *   <li>exige uma única instrução: {@code ;} fora de literal ou comentário é recusado;</li>
 *   <li>exige que a primeira palavra seja {@code select} ou {@code with};</li>
 *   <li>extrai os parâmetros nomeados para o bind.</li>
 * </ul>
 * A segurança não depende daqui: depende da transação somente leitura e do bind (ADR-016, item 7).
 */
public final class SqlLexer {

    /** Marca de que o texto começa por literal ou identificador entre aspas, não por palavra-chave. */
    private static final String LITERAL = "<literal>";

    private SqlLexer() {
    }

    public static ParsedSql parse(String text, SqlDialect dialect) {
        if (text == null || text.isBlank()) {
            throw new SqlRejectedException(SqlRejectedException.EMPTY, Map.of());
        }
        List<NamedParameter> params = new ArrayList<>();
        String firstKeyword = null;
        int n = text.length();
        int i = 0;
        while (i < n) {
            char c = text.charAt(i);
            char next = i + 1 < n ? text.charAt(i + 1) : '\0';

            if (c == '-' && next == '-') {
                i = skipLineComment(text, i);
            } else if (c == '/' && next == '*') {
                i = skipBlockComment(text, i, dialect);
            } else if (c == '\'') {
                boolean escapes = dialect.escapeStrings() && i > 0 && isEscapePrefix(text, i - 1);
                firstKeyword = firstKeyword == null ? LITERAL : firstKeyword;
                i = skipQuoted(text, i, '\'', escapes);
            } else if (c == '"') {
                firstKeyword = firstKeyword == null ? LITERAL : firstKeyword;
                i = skipQuoted(text, i, '"', false);
            } else if (c == '$' && dialect.dollarQuoting() && dollarTagEnd(text, i) > 0) {
                firstKeyword = firstKeyword == null ? LITERAL : firstKeyword;
                i = skipDollarQuoted(text, i);
            } else if (c == ';') {
                throw new SqlRejectedException(SqlRejectedException.MULTIPLE_STATEMENTS, Map.of("position", i));
            } else if (c == ':' && next == ':') {
                i += 2; // cast do PostgreSQL: valor::tipo
            } else if (c == ':' && isIdentifierStart(next) && (i == 0 || text.charAt(i - 1) != ':')) {
                int end = i + 1;
                while (end < n && (isIdentifierPart(text.charAt(end))
                        || (text.charAt(end) == '.' && end + 1 < n && isIdentifierStart(text.charAt(end + 1))))) {
                    end++;
                }
                params.add(new NamedParameter(text.substring(i + 1, end), i, end));
                i = end;
            } else if (isIdentifierStart(c)) {
                int end = i;
                while (end < n && isIdentifierPart(text.charAt(end))) {
                    end++;
                }
                if (firstKeyword == null) {
                    firstKeyword = text.substring(i, end).toLowerCase(Locale.ROOT);
                }
                i = end;
            } else {
                if (firstKeyword == null && !Character.isWhitespace(c) && c != '(') {
                    firstKeyword = String.valueOf(c);
                }
                i++;
            }
        }
        if (firstKeyword == null) {
            throw new SqlRejectedException(SqlRejectedException.EMPTY, Map.of());
        }
        if (!firstKeyword.equals("select") && !firstKeyword.equals("with")) {
            throw new SqlRejectedException(SqlRejectedException.NOT_A_QUERY, Map.of("keyword", firstKeyword));
        }
        return new ParsedSql(text, dialect, firstKeyword, params);
    }

    /** {@code E'...'} ou {@code e'...'}, sem ser fim de identificador maior ({@code nome'}). */
    private static boolean isEscapePrefix(String text, int pos) {
        char p = text.charAt(pos);
        if (p != 'E' && p != 'e') {
            return false;
        }
        return pos == 0 || !isIdentifierPart(text.charAt(pos - 1));
    }

    private static int skipLineComment(String text, int i) {
        int end = text.indexOf('\n', i);
        return end < 0 ? text.length() : end + 1;
    }

    private static int skipBlockComment(String text, int i, SqlDialect dialect) {
        int depth = 1;
        int j = i + 2;
        while (j < text.length()) {
            if (dialect.nestedBlockComments() && text.startsWith("/*", j)) {
                depth++;
                j += 2;
            } else if (text.startsWith("*/", j)) {
                depth--;
                j += 2;
                if (depth == 0) {
                    return j;
                }
            } else {
                j++;
            }
        }
        throw unterminated("comment", i);
    }

    private static int skipQuoted(String text, int i, char quote, boolean backslashEscapes) {
        int j = i + 1;
        while (j < text.length()) {
            char c = text.charAt(j);
            if (backslashEscapes && c == '\\') {
                j += 2;
                continue;
            }
            if (c == quote) {
                if (j + 1 < text.length() && text.charAt(j + 1) == quote) {
                    j += 2; // aspas dobradas
                    continue;
                }
                return j + 1;
            }
            j++;
        }
        throw unterminated(quote == '\'' ? "string" : "identifier", i);
    }

    /** Posição logo depois do segundo {@code $} da marca ({@code $$} ou {@code $tag$}), ou -1. */
    private static int dollarTagEnd(String text, int i) {
        if (i > 0 && isIdentifierPart(text.charAt(i - 1))) {
            return -1; // $ dentro de identificador, como em nome$1
        }
        int j = i + 1;
        while (j < text.length() && (Character.isLetter(text.charAt(j)) || text.charAt(j) == '_'
                || (j > i + 1 && Character.isDigit(text.charAt(j))))) {
            j++;
        }
        return j < text.length() && text.charAt(j) == '$' ? j + 1 : -1;
    }

    private static int skipDollarQuoted(String text, int i) {
        int tagEnd = dollarTagEnd(text, i);
        String tag = text.substring(i, tagEnd);
        int close = text.indexOf(tag, tagEnd);
        if (close < 0) {
            throw unterminated("dollar-quote", i);
        }
        return close + tag.length();
    }

    private static SqlRejectedException unterminated(String what, int position) {
        return new SqlRejectedException(SqlRejectedException.UNTERMINATED, Map.of("element", what, "position", position));
    }

    private static boolean isIdentifierStart(char c) {
        return Character.isLetter(c) || c == '_';
    }

    private static boolean isIdentifierPart(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '$';
    }
}
