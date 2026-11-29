package tech.integrall.archboard.core.configuracao;

/**
 * Limite que a instalação impõe a uma chave de tenant (RFC-005, seção 3.1 e regra 0).
 *
 * @param installationKey chave de instalação que dá o limite
 * @param kind            teto (o valor do tenant não passa dele) ou piso (não fica abaixo)
 */
public record Limit(String installationKey, Kind kind) {

    public enum Kind {
        CEILING,
        FLOOR
    }
}
