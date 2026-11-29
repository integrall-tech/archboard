package tech.integrall.archboard.core.dados.definicao;

/** Campo de saída declarado (RFC-002, seção 2): nome, tipo, papel, unidade e formato. */
public record OutputField(String field, String type, String role, String unit, String format) {
}
