package tech.integrall.archboard.core.dados.definicao;

/** Parâmetro declarado pelo dataset. */
public record ParamSpec(String name, ParamType type, boolean required) {
}
