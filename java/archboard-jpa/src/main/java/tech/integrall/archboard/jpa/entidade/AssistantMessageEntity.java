package tech.integrall.archboard.jpa.entidade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;

/** Fala de uma sessão do assistente, na tabela {@code assistant_message}; {@code seq} dá a ordem. */
@Entity
@Table(name = "assistant_message")
@IdClass(TenantKey.class)
public class AssistantMessageEntity {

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

    @Column(name = "role", nullable = false, length = 20)
    public String role;

    @Column(name = "text", nullable = false, columnDefinition = "text")
    public String text;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;
}
