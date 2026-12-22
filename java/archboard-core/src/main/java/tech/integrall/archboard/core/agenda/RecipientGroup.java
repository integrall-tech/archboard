package tech.integrall.archboard.core.agenda;

import java.util.Objects;

/**
 * Grupo de destinatários do tenant, como o hospedeiro o oferece (ADR-031, item 2).
 *
 * @param id   identificador estável, gravado na agenda
 * @param name nome mostrado no formulário da agenda
 */
public record RecipientGroup(String id, String name) {

    public RecipientGroup {
        Objects.requireNonNull(id, "id");
        name = name == null || name.isBlank() ? id : name;
    }
}
