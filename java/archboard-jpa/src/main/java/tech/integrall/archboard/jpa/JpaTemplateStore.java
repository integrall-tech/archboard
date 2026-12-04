package tech.integrall.archboard.jpa;

import java.util.List;
import java.util.Optional;
import tech.integrall.archboard.core.templates.DashboardTemplate;
import tech.integrall.archboard.core.templates.TemplateStore;
import tech.integrall.archboard.jpa.entidade.DashboardTemplateEntity;
import tech.integrall.archboard.jpa.entidade.TenantKey;

/** {@link TemplateStore} padrão, na tabela {@code dashboard_template}. */
public final class JpaTemplateStore implements TemplateStore {

    private static final String CAMPOS = "select new tech.integrall.archboard.core.templates.DashboardTemplate(t.id, '"
            + DashboardTemplate.TENANT + "', t.name, t.category, t.document, t.createdAt, t.createdBy) from DashboardTemplateEntity t";

    private final ArchBoardPersistence persistence;

    public JpaTemplateStore(ArchBoardPersistence persistence) {
        this.persistence = persistence;
    }

    @Override
    public void save(String tenantId, DashboardTemplate t, byte[] thumbnail) {
        persistence.runInTransaction(em -> {
            DashboardTemplateEntity e = new DashboardTemplateEntity();
            e.tenantId = tenantId;
            e.id = t.id();
            e.name = t.name();
            e.category = t.category();
            e.document = t.documentJson();
            e.thumbnail = thumbnail == null ? null : thumbnail.clone();
            e.createdAt = t.createdAt();
            e.createdBy = t.createdBy();
            em.persist(e);
        });
    }

    @Override
    public Optional<DashboardTemplate> find(String tenantId, String id) {
        return persistence.inTransaction(em -> em.createQuery(CAMPOS + " where t.tenantId = :t and t.id = :i", DashboardTemplate.class)
                .setParameter("t", tenantId).setParameter("i", id).getResultStream().findFirst());
    }

    @Override
    public List<DashboardTemplate> list(String tenantId) {
        return persistence.inTransaction(em -> em.createQuery(CAMPOS + " where t.tenantId = :t order by t.createdAt desc, t.id",
                        DashboardTemplate.class)
                .setParameter("t", tenantId).getResultList());
    }

    @Override
    public Optional<byte[]> thumbnail(String tenantId, String id) {
        return persistence.inTransaction(em -> em.createQuery(
                        "select t.thumbnail from DashboardTemplateEntity t where t.tenantId = :t and t.id = :i and t.thumbnail is not null",
                        byte[].class)
                .setParameter("t", tenantId).setParameter("i", id).getResultStream().findFirst());
    }

    @Override
    public boolean delete(String tenantId, String id) {
        return persistence.inTransaction(em -> {
            DashboardTemplateEntity e = em.find(DashboardTemplateEntity.class, new TenantKey(tenantId, id));
            if (e == null) {
                return false;
            }
            em.remove(e);
            return true;
        });
    }
}
