package tech.integrall.archboard.core.assistente;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Armazenamento das sessões do assistente (ADR-009, adendo de 03/12/2026, item 11). A implementação padrão é JPA
 * ({@code archboard-jpa}, migração {@code V6}); o hospedeiro pode fornecer outra, que passa na suíte de contrato.
 * Toda leitura é filtrada pelo tenant.
 */
public interface AssistantSessionStore {

    /**
     * Uma conversa sobre um painel, de um usuário.
     *
     * @param widgetTypesJson catálogo de tipos de widget da sessão, já conferido e filtrado ({@link WidgetTypeCatalog})
     */
    record Session(String id, String tenantId, String dashboardId, String userId, Instant createdAt, String widgetTypesJson) {
        public Session {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(tenantId, "tenantId");
            Objects.requireNonNull(dashboardId, "dashboardId");
            Objects.requireNonNull(userId, "userId");
            Objects.requireNonNull(createdAt, "createdAt");
            Objects.requireNonNull(widgetTypesJson, "widgetTypesJson");
        }
    }

    /** Uma fala: {@code user} ou {@code assistant} ({@link AssistantRequest.Turn}). */
    record Message(String id, String sessionId, String role, String text, Instant createdAt) {
        public Message {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(sessionId, "sessionId");
            Objects.requireNonNull(role, "role");
            Objects.requireNonNull(text, "text");
            Objects.requireNonNull(createdAt, "createdAt");
        }
    }

    /**
     * Um rascunho validado pelo núcleo, com a decisão do autor quando ela chegar.
     *
     * @param decision {@link #ACCEPTED}, {@link #DISCARDED} ou {@code null} enquanto pendente
     */
    record Draft(String id, String sessionId, String summary, String patchJson, Instant createdAt, String decision,
                 Instant decidedAt) {
        public static final String ACCEPTED = "accepted";
        public static final String DISCARDED = "discarded";

        public Draft {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(sessionId, "sessionId");
            Objects.requireNonNull(patchJson, "patchJson");
            Objects.requireNonNull(createdAt, "createdAt");
        }

        public boolean pending() {
            return decision == null;
        }
    }

    Session insert(String tenantId, Session session);

    Optional<Session> find(String tenantId, String sessionId);

    /** A sessão mais recente do usuário no painel. */
    Optional<Session> latest(String tenantId, String dashboardId, String userId);

    void appendMessage(String tenantId, Message message);

    /** Falas da sessão, da mais antiga à mais nova. */
    List<Message> messages(String tenantId, String sessionId);

    void insertDraft(String tenantId, Draft draft);

    Optional<Draft> findDraft(String tenantId, String sessionId, String draftId);

    /** Rascunhos da sessão, do mais antigo ao mais novo. */
    List<Draft> drafts(String tenantId, String sessionId);

    /**
     * Registra a decisão de um rascunho pendente. Rascunho inexistente ou já decidido não muda.
     *
     * @return o rascunho decidido, ou vazio se não havia rascunho pendente com esse id
     */
    Optional<Draft> decide(String tenantId, String sessionId, String draftId, String decision, Instant decidedAt);
}
