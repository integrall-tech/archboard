package tech.integrall.archboard.core.dados.definicao;

import java.util.Arrays;
import java.util.Optional;

/** Tipos de dataset (RFC-002, seção 3). {@code stream} entra com o grupo 3 do pacote add-http-and-stream-datasets. */
public enum DatasetType {
    SQL("sql", true),
    HTTP("http", true),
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

    /** Se o núcleo executa o tipo nesta versão. */
    public boolean implemented() {
        return implemented;
    }

    public static Optional<DatasetType> of(String value) {
        return Arrays.stream(values()).filter(t -> t.value.equals(value)).findFirst();
    }
}
