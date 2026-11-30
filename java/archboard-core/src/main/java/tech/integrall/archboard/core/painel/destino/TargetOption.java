package tech.integrall.archboard.core.painel.destino;

import java.util.Objects;

/**
 * Opção de destino oferecida ao diálogo de publicação.
 *
 * @param value valor gravado no destino (papel, id do usuário ou slot)
 * @param label texto para a pessoa
 */
public record TargetOption(String value, String label) {

    public TargetOption {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(label, "label");
    }
}
