package tech.integrall.archboard.core.configuracao;

/** Nível de um parâmetro (ADR-015). */
public enum SettingLevel {
    /** {@code application.yml}, prefixo {@code archboard.}; muda só com nova implantação. */
    INSTALLATION,
    /** Tabela {@code tenant_setting}, por API e tela; vale sem reiniciar. */
    TENANT
}
