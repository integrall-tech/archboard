package tech.integrall.archboard.core.dados.definicao;

import java.util.Arrays;
import java.util.Optional;

/**
 * Tipos de parâmetro de dataset. {@code dateRange} chega como {@code {"inicio": "2026-11-01", "fim":
 * "2026-11-30"}} e é usado como {@code :nome.inicio} e {@code :nome.fim} (RFC-002, seções 2 e 4).
 */
public enum ParamType {
    STRING("string"),
    INTEGER("integer"),
    NUMBER("number"),
    BOOLEAN("boolean"),
    DATE("date"),
    DATE_RANGE("dateRange"),
    STRING_LIST("stringList");

    private final String value;

    ParamType(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static Optional<ParamType> of(String value) {
        return Arrays.stream(values()).filter(t -> t.value.equals(value)).findFirst();
    }
}
