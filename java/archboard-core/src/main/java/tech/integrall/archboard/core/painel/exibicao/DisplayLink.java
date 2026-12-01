package tech.integrall.archboard.core.painel.exibicao;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;

/**
 * Link de exibição de telão (ADR-024): liga uma publicação a um escopo fixo, com validade e revogação. Guarda
 * só o hash SHA-256 do token; o token aparece uma única vez, na criação.
 *
 * @param id          identificador do link (também no usuário sintético {@code display:<id>})
 * @param tenantId    tenant da publicação
 * @param dashboardId painel da publicação
 * @param releaseId   publicação exibida; republicar ou reverter não muda o link
 * @param name        nome para quem gere (ex.: "TV da sala de vendas")
 * @param tokenHash   SHA-256 do token, em hexadecimal
 * @param attributes  atributos de escopo fixos (os mesmos dos datasets, ex.: {@code vendedorId})
 * @param expiresAt   fim da validade
 * @param revokedAt   quando foi revogado, ou {@code null}
 * @param lastUsedAt  último uso, ou {@code null}
 */
public record DisplayLink(String id, String tenantId, String dashboardId, String releaseId, String name, String tokenHash,
                          Map<String, Object> attributes, Instant expiresAt, Instant createdAt, String createdBy,
                          Instant revokedAt, String revokedBy, Instant lastUsedAt) {

    /** Estado do link num instante. */
    public enum Status { ACTIVE, REVOKED, EXPIRED }

    public DisplayLink {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(releaseId, "releaseId");
        Objects.requireNonNull(tokenHash, "tokenHash");
        Objects.requireNonNull(expiresAt, "expiresAt");
        attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
    }

    public Status status(Instant now) {
        if (revokedAt != null) {
            return Status.REVOKED;
        }
        return now.isBefore(expiresAt) ? Status.ACTIVE : Status.EXPIRED;
    }

    public DisplayLink revoked(Instant at, String by) {
        return new DisplayLink(id, tenantId, dashboardId, releaseId, name, tokenHash, attributes, expiresAt, createdAt,
                createdBy, at, by, lastUsedAt);
    }

    public DisplayLink used(Instant at) {
        return new DisplayLink(id, tenantId, dashboardId, releaseId, name, tokenHash, attributes, expiresAt, createdAt,
                createdBy, revokedAt, revokedBy, at);
    }
}
