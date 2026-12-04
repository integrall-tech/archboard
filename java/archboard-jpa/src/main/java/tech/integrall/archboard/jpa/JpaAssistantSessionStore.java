package tech.integrall.archboard.jpa;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import tech.integrall.archboard.core.assistente.AssistantSessionStore;
import tech.integrall.archboard.jpa.entidade.AssistantDraftEntity;
import tech.integrall.archboard.jpa.entidade.AssistantMessageEntity;
import tech.integrall.archboard.jpa.entidade.AssistantSessionEntity;
import tech.integrall.archboard.jpa.entidade.TenantKey;

/** {@link AssistantSessionStore} padrão, nas tabelas {@code assistant_*} (migração {@code V6}). */
public final class JpaAssistantSessionStore implements AssistantSessionStore {

    private final ArchBoardPersistence persistence;

    public JpaAssistantSessionStore(ArchBoardPersistence persistence) {
        this.persistence = persistence;
    }

    @Override
    public Session insert(String tenantId, Session s) {
        persistence.runInTransaction(em -> {
            AssistantSessionEntity e = new AssistantSessionEntity();
            e.tenantId = tenantId;
            e.id = s.id();
            e.dashboardId = s.dashboardId();
            e.userId = s.userId();
            e.createdAt = s.createdAt();
            e.widgetTypes = s.widgetTypesJson();
            em.persist(e);
        });
        return s;
    }

    @Override
    public Optional<Session> find(String tenantId, String sessionId) {
        return persistence.inTransaction(em -> Optional.ofNullable(em.find(AssistantSessionEntity.class, new TenantKey(tenantId, sessionId)))
                .map(JpaAssistantSessionStore::session));
    }

    @Override
    public Optional<Session> latest(String tenantId, String dashboardId, String userId) {
        return persistence.inTransaction(em -> em.createQuery("select s from AssistantSessionEntity s where s.tenantId = :t"
                        + " and s.dashboardId = :d and s.userId = :u order by s.createdAt desc, s.id desc", AssistantSessionEntity.class)
                .setParameter("t", tenantId).setParameter("d", dashboardId).setParameter("u", userId)
                .setMaxResults(1).getResultStream().findFirst().map(JpaAssistantSessionStore::session));
    }

    @Override
    public void appendMessage(String tenantId, Message m) {
        persistence.runInTransaction(em -> {
            if (em.find(AssistantSessionEntity.class, new TenantKey(tenantId, m.sessionId())) == null) {
                return;
            }
            AssistantMessageEntity e = new AssistantMessageEntity();
            e.tenantId = tenantId;
            e.id = m.id();
            e.sessionId = m.sessionId();
            e.role = m.role();
            e.text = m.text();
            e.createdAt = m.createdAt();
            em.persist(e);
        });
    }

    @Override
    public List<Message> messages(String tenantId, String sessionId) {
        return persistence.inTransaction(em -> em.createQuery("select m from AssistantMessageEntity m where m.tenantId = :t"
                        + " and m.sessionId = :s order by m.seq", AssistantMessageEntity.class)
                .setParameter("t", tenantId).setParameter("s", sessionId).getResultStream()
                .map(e -> new Message(e.id, e.sessionId, e.role, e.text, e.createdAt)).toList());
    }

    @Override
    public void insertDraft(String tenantId, Draft d) {
        persistence.runInTransaction(em -> {
            if (em.find(AssistantSessionEntity.class, new TenantKey(tenantId, d.sessionId())) == null) {
                return;
            }
            AssistantDraftEntity e = new AssistantDraftEntity();
            e.tenantId = tenantId;
            e.id = d.id();
            e.sessionId = d.sessionId();
            e.summary = d.summary();
            e.patch = d.patchJson();
            e.createdAt = d.createdAt();
            e.decision = d.decision();
            e.decidedAt = d.decidedAt();
            em.persist(e);
        });
    }

    @Override
    public Optional<Draft> findDraft(String tenantId, String sessionId, String draftId) {
        return persistence.inTransaction(em -> Optional.ofNullable(em.find(AssistantDraftEntity.class, new TenantKey(tenantId, draftId)))
                .filter(e -> e.sessionId.equals(sessionId)).map(JpaAssistantSessionStore::draft));
    }

    @Override
    public List<Draft> drafts(String tenantId, String sessionId) {
        return persistence.inTransaction(em -> em.createQuery("select d from AssistantDraftEntity d where d.tenantId = :t"
                        + " and d.sessionId = :s order by d.seq", AssistantDraftEntity.class)
                .setParameter("t", tenantId).setParameter("s", sessionId).getResultStream()
                .map(JpaAssistantSessionStore::draft).toList());
    }

    @Override
    public Optional<Draft> decide(String tenantId, String sessionId, String draftId, String decision, Instant decidedAt) {
        return persistence.inTransaction(em -> {
            // A conferência de "pendente" e a gravação são atômicas: duas decisões simultâneas, só uma vale.
            int updated = em.createQuery("update AssistantDraftEntity d set d.decision = :dec, d.decidedAt = :at"
                            + " where d.tenantId = :t and d.sessionId = :s and d.id = :id and d.decision is null")
                    .setParameter("dec", decision).setParameter("at", decidedAt).setParameter("t", tenantId)
                    .setParameter("s", sessionId).setParameter("id", draftId).executeUpdate();
            if (updated == 0) {
                return Optional.<Draft>empty();
            }
            em.clear();
            return Optional.ofNullable(em.find(AssistantDraftEntity.class, new TenantKey(tenantId, draftId)))
                    .map(JpaAssistantSessionStore::draft);
        });
    }

    private static Session session(AssistantSessionEntity e) {
        return new Session(e.id, e.tenantId, e.dashboardId, e.userId, e.createdAt, e.widgetTypes);
    }

    private static Draft draft(AssistantDraftEntity e) {
        return new Draft(e.id, e.sessionId, e.summary, e.patch, e.createdAt, e.decision, e.decidedAt);
    }
}
