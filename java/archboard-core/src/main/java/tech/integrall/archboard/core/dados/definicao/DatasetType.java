package tech.integrall.archboard.core.dados.definicao;

import java.util.Arrays;
import java.util.Optional;

/** Tipos de dataset (RFC-002, seção 3). Neste pacote executam {@code sql}, {@code provider} e {@code static}. */
public enum DatasetType {
    SQL("sql", true),
    HTTP("http", false),
    PROVIDER("provider", true),
    STATIC("static", true),
    STREAM("stream", false);

    private final String value;
    private final boolean implemented;

    DatasetType(String value, boolean implemented) {
        this.value = value;
        this.implemented = implemented;
    }

    public String value() {
        return value;
    }

    /** {@code http} e {@code stream} entram com o pacote add-http-and-stream-datasets. */
    public boolean implemented() {
        return implemented;
    }

    public static Optional<DatasetType> of(String value) {
        return Arrays.stream(values()).filter(t -> t.value.equals(value)).findFirst();
    }
}
