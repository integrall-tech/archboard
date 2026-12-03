package tech.integrall.archboard.jpa.entidade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;

/** Sessão do assistente (ADR-009, adendo), na tabela {@code assistant_session}. */
@Entity
@Table(name = "assistant_session")
@IdClass(TenantKey.class)
public class AssistantSessionEntity {

    @Id
    @Column(name = "tenant_id", nullable = false, length = 100)
    public String tenantId;

    @Id
    @Column(name = "id", nullable = false, length = 100)
    public String id;

    @Column(name = "dashboard_id", nullable = false, length = 100)
    public String dashboardId;

    @Column(name = "user_id", nullable = false, length = 200)
    public String userId;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "widget_types", nullable = false, columnDefinition = "text")
    public String widgetTypes;
}
