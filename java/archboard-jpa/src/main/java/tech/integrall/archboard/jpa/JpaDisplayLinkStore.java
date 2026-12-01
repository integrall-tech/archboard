package tech.integrall.archboard.jpa;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import tech.integrall.archboard.core.painel.exibicao.DisplayLink;
import tech.integrall.archboard.core.painel.exibicao.DisplayLinkStore;
import tech.integrall.archboard.jpa.entidade.DisplayLinkEntity;
import tech.integrall.archboard.jpa.entidade.TenantKey;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** {@link DisplayLinkStore} padrão, na tabela {@code display_link} (ADR-024). */
public final class JpaDisplayLinkStore implements DisplayLinkStore {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final TypeReference<Map<String, Object>> MAPA = new TypeReference<>() { };

    private final ArchBoardPersistence persistence;

    public JpaDisplayLinkStore(ArchBoardPersistence persistence) {
        this.persistence = persistence;
    }

    @Override
    public DisplayLink save(DisplayLink l) {
        persistence.runInTransaction(em -> {
            DisplayLinkEntity e = em.find(DisplayLinkEntity.class, new TenantKey(l.tenantId(), l.id()));
            boolean novo = e == null;
            if (novo) {
                e = new DisplayLinkEntity();
                e.tenantId = l.tenantId();
                e.id = l.id();
            }
            e.dashboardId = l.dashboardId();
            e.releaseId = l.releaseId();
            e.name = l.name();
            e.tokenHash = l.tokenHash();
            e.attributes = MAPPER.writeValueAsString(l.attributes());
            e.expiresAt = l.expiresAt();
            e.createdAt = l.createdAt();
            e.createdBy = l.createdBy();
            e.revokedAt = l.revokedAt();
            e.revokedBy = l.revokedBy();
            e.lastUsedAt = l.lastUsedAt();
            if (novo) {
                em.persist(e);
            }
        });
        return l;
    }

    @Override
    public Optional<DisplayLink> find(String tenantId, String id) {
        return persistence.inTransaction(em -> Optional.ofNullable(em.find(DisplayLinkEntity.class, new TenantKey(tenantId, id)))
                .map(JpaDisplayLinkStore::toRecord));
    }

    @Override
    public Optional<DisplayLink> findByTokenHash(String tokenHash) {
        return persistence.inTransaction(em -> em.createQuery(
                        "select l from DisplayLinkEntity l where l.tokenHash = :h", DisplayLinkEntity.class)
                .setParameter("h", tokenHash).getResultStream().findFirst().map(JpaDisplayLinkStore::toRecord));
    }

    @Override
    public List<DisplayLink> list(String tenantId, String releaseId) {
        return persistence.inTransaction(em -> em.createQuery(
                        "select l from DisplayLinkEntity l where l.tenantId = :t and l.releaseId = :r order by l.createdAt desc",
                        DisplayLinkEntity.class)
                .setParameter("t", tenantId).setParameter("r", releaseId).getResultStream().map(JpaDisplayLinkStore::toRecord).toList());
    }

    private static DisplayLink toRecord(DisplayLinkEntity e) {
        return new DisplayLink(e.id, e.tenantId, e.dashboardId, e.releaseId, e.name, e.tokenHash, MAPPER.readValue(e.attributes, MAPA),
                e.expiresAt, e.createdAt, e.createdBy, e.revokedAt, e.revokedBy, e.lastUsedAt);
    }
}
