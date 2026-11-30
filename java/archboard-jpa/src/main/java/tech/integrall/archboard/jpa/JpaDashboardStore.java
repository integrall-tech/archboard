package tech.integrall.archboard.jpa;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;
import tech.integrall.archboard.core.painel.armazenamento.DashboardRelease;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;
import tech.integrall.archboard.core.painel.armazenamento.DashboardVersion;
import tech.integrall.archboard.core.painel.armazenamento.ReleaseTarget;
import tech.integrall.archboard.jpa.entidade.DashboardEntity;
import tech.integrall.archboard.jpa.entidade.DashboardReleaseEntity;
import tech.integrall.archboard.jpa.entidade.DashboardVersionEntity;
import tech.integrall.archboard.jpa.entidade.ReleaseTargetEntity;
import tech.integrall.archboard.jpa.entidade.TenantKey;

/**
 * {@link DashboardStore} padrão, em PostgreSQL pelo JPA. Toda consulta filtra pelo tenant recebido; as
 * chaves compostas e as chaves estrangeiras com tenant garantem o mesmo no banco.
 */
public final class JpaDashboardStore implements DashboardStore {

    private final ArchBoardPersistence persistence;

    public JpaDashboardStore(ArchBoardPersistence persistence) {
        this.persistence = persistence;
    }

    // ---------------------------------------------------------------------------------------------
    // Rascunho

    @Override
    public DashboardDraft insert(String tenantId, DashboardDraft draft) {
        return persistence.inTransaction(em -> {
            DashboardEntity e = new DashboardEntity();
            e.tenantId = tenantId;
            e.id = draft.id();
            e.name = draft.name();
            e.document = draft.documentJson();
            e.createdAt = draft.createdAt();
            e.createdBy = draft.createdBy();
            e.updatedAt = draft.updatedAt();
            e.updatedBy = draft.updatedBy();
            e.activeReleaseId = null;
            em.persist(e);
            return toDraft(e);
        });
    }

    @Override
    public Optional<DashboardDraft> find(String tenantId, String dashboardId) {
        return persistence.inTransaction(em -> Optional.ofNullable(dashboard(em, tenantId, dashboardId)).map(JpaDashboardStore::toDraft));
    }

    @Override
    public List<DashboardDraft> list(String tenantId) {
        return persistence.inTransaction(em -> em.createQuery(
                        "select d from DashboardEntity d where d.tenantId = :t order by d.name, d.id", DashboardEntity.class)
                .setParameter("t", tenantId)
                .getResultStream().map(JpaDashboardStore::toDraft).toList());
    }

    @Override
    public Optional<DashboardDraft> update(String tenantId, DashboardDraft draft) {
        return persistence.inTransaction(em -> {
            DashboardEntity e = dashboard(em, tenantId, draft.id());
            if (e == null) {
                return Optional.<DashboardDraft>empty();
            }
            e.name = draft.name();
            e.document = draft.documentJson();
            e.updatedAt = draft.updatedAt();
            e.updatedBy = draft.updatedBy();
            return Optional.of(toDraft(e));
        });
    }

    /** Trava a linha do painel, confere a última gravação e grava, na mesma transação (ADR-023). */
    @Override
    public Optional<DashboardDraft> updateIfUnchanged(String tenantId, DashboardDraft draft, Instant expectedUpdatedAt) {
        return persistence.inTransaction(em -> {
            DashboardEntity e = em.find(DashboardEntity.class, new TenantKey(tenantId, draft.id()), LockModeType.PESSIMISTIC_WRITE);
            if (e == null || !DashboardDraft.revisionOf(e.updatedAt).equals(DashboardDraft.revisionOf(expectedUpdatedAt))) {
                return Optional.<DashboardDraft>empty();
            }
            e.name = draft.name();
            e.document = draft.documentJson();
            e.updatedAt = draft.updatedAt();
            e.updatedBy = draft.updatedBy();
            return Optional.of(toDraft(e));
        });
    }

    @Override
    public boolean delete(String tenantId, String dashboardId) {
        return persistence.inTransaction(em -> {
            DashboardEntity e = dashboard(em, tenantId, dashboardId);
            if (e == null) {
                return false;
            }
            // Versões, publicações e destinos saem pelas chaves estrangeiras com on delete cascade.
            em.remove(e);
            return true;
        });
    }

    // ---------------------------------------------------------------------------------------------
    // Versões

    @Override
    public DashboardVersion addVersion(String tenantId, DashboardVersion version) {
        return persistence.inTransaction(em -> {
            lockDashboard(em, tenantId, version.dashboardId());
            DashboardVersionEntity e = new DashboardVersionEntity();
            e.tenantId = tenantId;
            e.id = UUID.randomUUID().toString();
            e.dashboardId = version.dashboardId();
            e.number = nextNumber(em, "DashboardVersionEntity", tenantId, version.dashboardId());
            e.document = version.documentJson();
            e.label = version.label();
            e.createdAt = version.createdAt();
            e.createdBy = version.createdBy();
            em.persist(e);
            return toVersion(e);
        });
    }

    @Override
    public List<DashboardVersion> versions(String tenantId, String dashboardId) {
        return persistence.inTransaction(em -> em.createQuery(
                        "select v from DashboardVersionEntity v where v.tenantId = :t and v.dashboardId = :d order by v.number desc",
                        DashboardVersionEntity.class)
                .setParameter("t", tenantId).setParameter("d", dashboardId)
                .getResultStream().map(JpaDashboardStore::toVersion).toList());
    }

    @Override
    public Optional<DashboardVersion> version(String tenantId, String dashboardId, int number) {
        return persistence.inTransaction(em -> em.createQuery(
                        "select v from DashboardVersionEntity v where v.tenantId = :t and v.dashboardId = :d and v.number = :n",
                        DashboardVersionEntity.class)
                .setParameter("t", tenantId).setParameter("d", dashboardId).setParameter("n", number)
                .getResultStream().findFirst().map(JpaDashboardStore::toVersion));
    }

    // ---------------------------------------------------------------------------------------------
    // Publicações

    @Override
    public DashboardRelease addRelease(String tenantId, DashboardRelease release) {
        return persistence.inTransaction(em -> {
            DashboardEntity dashboard = lockDashboard(em, tenantId, release.dashboardId());
            DashboardReleaseEntity e = new DashboardReleaseEntity();
            e.tenantId = tenantId;
            e.id = UUID.randomUUID().toString();
            e.dashboardId = release.dashboardId();
            e.number = nextNumber(em, "DashboardReleaseEntity", tenantId, release.dashboardId());
            e.document = release.documentJson();
            e.datasets = release.datasets().toArray(String[]::new);
            e.publishedAt = release.publishedAt();
            e.publishedBy = release.publishedBy();
            em.persist(e);
            for (ReleaseTarget target : release.targets()) {
                ReleaseTargetEntity t = new ReleaseTargetEntity();
                t.tenantId = tenantId;
                t.id = UUID.randomUUID().toString();
                t.releaseId = e.id;
                t.slot = target.slot();
                t.role = target.role();
                t.userId = target.userId();
                em.persist(t);
            }
            em.flush();
            dashboard.activeReleaseId = e.id;
            return toRelease(e, release.targets());
        });
    }

    @Override
    public Optional<DashboardRelease> release(String tenantId, String releaseId) {
        return persistence.inTransaction(em -> Optional
                .ofNullable(em.find(DashboardReleaseEntity.class, new TenantKey(tenantId, releaseId)))
                .map(e -> toRelease(e, targets(em, tenantId, List.of(e.id)).getOrDefault(e.id, List.of()))));
    }

    @Override
    public List<DashboardRelease> releases(String tenantId, String dashboardId) {
        return persistence.inTransaction(em -> withTargets(em, tenantId, em.createQuery(
                        "select r from DashboardReleaseEntity r where r.tenantId = :t and r.dashboardId = :d order by r.number desc",
                        DashboardReleaseEntity.class)
                .setParameter("t", tenantId).setParameter("d", dashboardId)
                .getResultList()));
    }

    @Override
    public boolean activateRelease(String tenantId, String dashboardId, String releaseId) {
        return persistence.inTransaction(em -> {
            DashboardEntity dashboard = dashboard(em, tenantId, dashboardId);
            DashboardReleaseEntity release = em.find(DashboardReleaseEntity.class, new TenantKey(tenantId, releaseId));
            if (dashboard == null || release == null || !release.dashboardId.equals(dashboardId)) {
                return false;
            }
            dashboard.activeReleaseId = releaseId;
            return true;
        });
    }

    @Override
    public List<DashboardRelease> activeReleasesFor(String tenantId, String slot, String userId, Set<String> roles) {
        return persistence.inTransaction(em -> {
            List<DashboardReleaseEntity> active = em.createQuery(
                            "select r from DashboardReleaseEntity r, DashboardEntity d"
                                    + " where d.tenantId = :t and r.tenantId = :t and r.id = d.activeReleaseId"
                                    + " order by r.publishedAt desc, r.number desc",
                            DashboardReleaseEntity.class)
                    .setParameter("t", tenantId)
                    .getResultList();
            // A regra de alcance é uma só, a do núcleo (ReleaseTarget.matches).
            return withTargets(em, tenantId, active).stream()
                    .filter(r -> r.targets().stream().anyMatch(t -> t.matches(slot, userId, roles)))
                    .toList();
        });
    }

    // ---------------------------------------------------------------------------------------------

    private static DashboardEntity dashboard(EntityManager em, String tenantId, String id) {
        return em.find(DashboardEntity.class, new TenantKey(tenantId, id));
    }

    /** Trava o painel até o fim da transação: numeração de versão e publicação sem corrida. */
    private static DashboardEntity lockDashboard(EntityManager em, String tenantId, String id) {
        DashboardEntity e = em.find(DashboardEntity.class, new TenantKey(tenantId, id), LockModeType.PESSIMISTIC_WRITE);
        if (e == null) {
            throw new IllegalStateException("painel inexistente no tenant: " + id);
        }
        return e;
    }

    private static int nextNumber(EntityManager em, String entity, String tenantId, String dashboardId) {
        Integer max = em.createQuery("select max(x.number) from " + entity
                        + " x where x.tenantId = :t and x.dashboardId = :d", Integer.class)
                .setParameter("t", tenantId).setParameter("d", dashboardId)
                .getSingleResult();
        return max == null ? 1 : max + 1;
    }

    private static Map<String, List<ReleaseTarget>> targets(EntityManager em, String tenantId, List<String> releaseIds) {
        Map<String, List<ReleaseTarget>> byRelease = new LinkedHashMap<>();
        if (releaseIds.isEmpty()) {
            return byRelease;
        }
        em.createQuery("select t from ReleaseTargetEntity t where t.tenantId = :t and t.releaseId in :ids", ReleaseTargetEntity.class)
                .setParameter("t", tenantId).setParameter("ids", releaseIds)
                .getResultStream()
                .forEach(t -> byRelease.computeIfAbsent(t.releaseId, k -> new ArrayList<>())
                        .add(new ReleaseTarget(t.slot, t.role, t.userId)));
        return byRelease;
    }

    private static List<DashboardRelease> withTargets(EntityManager em, String tenantId, List<DashboardReleaseEntity> releases) {
        Map<String, List<ReleaseTarget>> byRelease = targets(em, tenantId, releases.stream().map(r -> r.id).toList());
        return releases.stream().map(r -> toRelease(r, byRelease.getOrDefault(r.id, List.of()))).toList();
    }

    private static DashboardDraft toDraft(DashboardEntity e) {
        return new DashboardDraft(e.id, e.name, e.document, e.createdAt, e.createdBy, e.updatedAt, e.updatedBy, e.activeReleaseId);
    }

    private static DashboardVersion toVersion(DashboardVersionEntity e) {
        return new DashboardVersion(e.id, e.dashboardId, e.number, e.document, e.label, e.createdAt, e.createdBy);
    }

    private static DashboardRelease toRelease(DashboardReleaseEntity e, List<ReleaseTarget> targets) {
        return new DashboardRelease(e.id, e.dashboardId, e.number, e.document, Arrays.asList(e.datasets), targets,
                e.publishedAt, e.publishedBy);
    }
}
