package tech.integrall.archboard.core.agenda;

import java.util.Objects;
import tech.integrall.archboard.core.escopo.Scope;

/**
 * O que um tíquete de desenho abre (ADR-031, item 6): uma publicação, com o escopo de um destinatário.
 *
 * @param tenantId  tenant
 * @param releaseId publicação
 * @param scope     escopo do destinatário
 */
public record RenderTicket(String tenantId, String releaseId, Scope scope) {

    public RenderTicket {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(releaseId, "releaseId");
        Objects.requireNonNull(scope, "scope");
    }
}
