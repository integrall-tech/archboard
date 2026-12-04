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

    /** {@code parent} aponta para widget que não existe no painel. Parâmetro {@code value}. Regra do núcleo (ADR-022). */
    public static final String PARENT_NOT_FOUND = "widget.parent.not-found";
    /** O pai não é de estrutura ({@code tabs}, {@code container}, {@code group}, {@code carousel}). Parâmetro {@code type}. */
    public static final String PARENT_NOT_STRUCTURE = "widget.parent.not-structure";
    /** A cadeia de pais volta ao próprio widget. */
    public static final String PARENT_CYCLE = "widget.parent.cycle";
    /** Mais níveis de estrutura que o permitido. Parâmetro {@code limit}. */
    public static final String PARENT_TOO_DEEP = "widget.parent.too-deep";
    /** Em {@code tabs} ou {@code carousel}, slot ausente ou fora das chaves declaradas. Parâmetros {@code value} e {@code allowed}. */
    public static final String PARENT_SLOT = "widget.parent.slot-unknown";
    /**
     * {@code iframe} com {@code props.url} que não é {@code https} ou com origem fora de
     * {@code widgets.iframe-allowed-origins}. Parâmetros {@code value}, {@code allowed} e {@code setting} (RFC-003, seção 4).
     */
    public static final String IFRAME_ORIGIN = "widget.iframe.origin";

    private ViolationCodes() {
    }
}
