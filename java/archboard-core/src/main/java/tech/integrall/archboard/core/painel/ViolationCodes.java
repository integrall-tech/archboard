package tech.integrall.archboard.core.painel;

/**
 * Códigos estáveis das violações de painel. Os do esquema repetem a palavra-chave do JSON Schema que
 * falhou; os demais são regras do núcleo que o esquema não expressa.
 */
public final class ViolationCodes {

    /** Texto que não é JSON. */
    public static final String MALFORMED_JSON = "json";
    /** Campo obrigatório ausente. */
    public static final String REQUIRED = "required";
    /** Tipo diferente do declarado, inclusive {@code null} onde o esquema pede um tipo. */
    public static final String TYPE = "type";
    /** Valor fora da enumeração. Parâmetro {@code allowed}. */
    public static final String ENUM = "enum";
    /** Valor diferente do fixado. Parâmetro {@code expected}. */
    public static final String CONST = "const";
    /** Texto mais curto que o mínimo. Parâmetro {@code limit}. */
    public static final String MIN_LENGTH = "minLength";
    /** Número abaixo do mínimo. Parâmetro {@code limit}. */
    public static final String MINIMUM = "minimum";
    /** Identificador repetido. Parâmetro {@code value}. Regra do núcleo, fora do esquema. */
    public static final String DUPLICATE = "duplicate";
    /** {@code schemaVersion} maior que a que o núcleo conhece. Parâmetro {@code current}. */
    public static final String UNSUPPORTED_VERSION = "schemaVersion.unsupported";
    /** {@code schemaVersion} sem migração até a atual. Parâmetro {@code current}. */
    public static final String UNKNOWN_VERSION = "schemaVersion.unknown";

    private ViolationCodes() {
    }
}
