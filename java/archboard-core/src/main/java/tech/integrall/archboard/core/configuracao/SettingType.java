package tech.integrall.archboard.core.configuracao;

/** Tipo do valor de um parâmetro e o formato aceito na gravação e na configuração. */
public enum SettingType {
    /** Texto. */
    TEXT,
    /** Inteiro. */
    INTEGER,
    /** {@code true} ou {@code false}. */
    BOOLEAN,
    /** Duração: número seguido de {@code ms}, {@code s}, {@code m}, {@code h} ou {@code d}, como {@code 15s}. */
    DURATION,
    /** Tamanho: número seguido de {@code B}, {@code KB}, {@code MB} ou {@code GB}, como {@code 5MB}. */
    SIZE,
    /** Um valor de uma lista fechada. */
    ENUM,
    /** Lista de textos; com valores permitidos, cada item precisa estar entre eles. */
    LIST,
    /** Mapa de texto para inteiro, como as larguras de quebra da grade. */
    INTEGER_MAP
}
