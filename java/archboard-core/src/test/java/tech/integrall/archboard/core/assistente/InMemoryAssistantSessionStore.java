package tech.integrall.archboard.core.assistente;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Sessões do assistente em memória, para os testes do núcleo. */
public final class InMemoryAssistantSessionStore implements AssistantSessionStore {

    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final List<Message> messages = new ArrayList<>();
    private final Map<String, Draft> drafts = new ConcurrentHashMap<>();

    private static String key(String tenantId, String id) {
        return tenantId + "|" + id;
    }

    @Override
    public Session insert(String tenantId, Session session) {
        sessions.put(key(tenantId, session.id()), session);
        return session;
    }

    @Override
    public Optional<Session> find(String tenantId, String sessionId) {
        return Optional.ofNullable(sessions.get(key(tenantId, sessionId)));
    }

    @Override
    public Optional<Session> latest(String tenantId, String dashboardId, String userId) {
        return sessions.values().stream()
                .filter(s -> s.tenantId().equals(tenantId) && s.dashboardId().equals(dashboardId) && s.userId().equals(userId))
                .max(Comparator.comparing(Session::createdAt).thenComparing(Session::id));
    }

    @Override
    public synchronized void appendMessage(String tenantId, Message message) {
        if (find(tenantId, message.sessionId()).isPresent()) {
            messages.add(message);
        }
    }

    @Override
    public synchronized List<Message> messages(String tenantId, String sessionId) {
        if (find(tenantId, sessionId).isEmpty()) {
            return List.of();
        }
        return messages.stream().filter(m -> m.sessionId().equals(sessionId)).toList();
    }

    @Override
    public void insertDraft(String tenantId, Draft draft) {
        if (find(tenantId, draft.sessionId()).isPresent()) {
            drafts.put(key(tenantId, draft.id()), draft);
        }
    }

    @Override
    public Optional<Draft> findDraft(String tenantId, String sessionId, String draftId) {
        return Optional.ofNullable(drafts.get(key(tenantId, draftId))).filter(d -> d.sessionId().equals(sessionId));
    }

    @Override
    public List<Draft> drafts(String tenantId, String sessionId) {
        return drafts.entrySet().stream()
                .filter(e -> e.getKey().startsWith(tenantId + "|") && e.getValue().sessionId().equals(sessionId))
                .map(Map.Entry::getValue)
                .sorted(Comparator.comparing(Draft::createdAt).thenComparing(Draft::id))
                .toList();
    }

    @Override
    public synchronized Optional<Draft> decide(String tenantId, String sessionId, String draftId, String decision, Instant decidedAt) {
        return findDraft(tenantId, sessionId, draftId).filter(Draft::pending).map(d -> {
            Draft decided = new Draft(d.id(), d.sessionId(), d.summary(), d.patchJson(), d.createdAt(), decision, decidedAt);
            drafts.put(key(tenantId, draftId), decided);
            return decided;
        });
    }
}
