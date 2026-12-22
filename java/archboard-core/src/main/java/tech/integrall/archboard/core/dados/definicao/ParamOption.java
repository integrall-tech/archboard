package tech.integrall.archboard.core.dados.definicao;

/**
 * Valor aceito por um parâmetro de dataset, declarado pela fonte (ADR-031, item 13; spec data-access,
 * "Opções de parâmetro").
 *
 * @param value valor enviado na chamada de dados
 * @param label rótulo mostrado no designer; {@code null} mostra o próprio valor
 */
public record ParamOption(String value, String label) {

    public ParamOption {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("option value is required");
        }
        if (label != null && label.isBlank()) {
            label = null;
        }
    }
}
