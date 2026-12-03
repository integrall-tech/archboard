package tech.integrall.archboard.jpa.entidade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;

/** Rascunho do assistente e a decisão do autor, na tabela {@code assistant_draft}; {@code seq} dá a ordem. */
@Entity
@Table(name = "assistant_draft")
@IdClass(TenantKey.class)
public class AssistantDraftEntity {

    @Id
    @Column(name = "tenant_id", nullable = false, length = 100)
    public String tenantId;

    @Id
    @Column(name = "id", nullable = false, length = 100)
    public String id;

    /** Preenchida pelo banco. */
    @Column(name = "seq", insertable = false, updatable = false)
    public Long seq;

    @Column(name = "session_id", nullable = false, length = 100)
    public String sessionId;

    @Column(name = "summary", columnDefinition = "text")
    public String summary;

    @Column(name = "patch", nullable = false, columnDefinition = "text")
    public String patch;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "decision", length = 20)
    public String decision;

    @Column(name = "decided_at")
    public Instant decidedAt;
}
