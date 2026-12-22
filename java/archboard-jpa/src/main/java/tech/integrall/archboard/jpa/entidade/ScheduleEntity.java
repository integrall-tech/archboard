package tech.integrall.archboard.jpa.entidade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;

/** Agenda de envio (ADR-031), na tabela {@code dashboard_schedule}. */
@Entity
@Table(name = "dashboard_schedule")
@IdClass(TenantKey.class)
public class ScheduleEntity {

    @Id
    @Column(name = "tenant_id", nullable = false, length = 100)
    public String tenantId;

    @Id
    @Column(name = "id", nullable = false, length = 100)
    public String id;

    @Column(name = "dashboard_id", nullable = false, length = 100)
    public String dashboardId;

    @Column(name = "frequency", nullable = false, length = 20)
    public String frequency;

    @Column(name = "day_of_week", length = 20)
    public String dayOfWeek;

    @Column(name = "day_of_month")
    public Integer dayOfMonth;

    @Column(name = "run_time", nullable = false, length = 5)
    public String runTime;

    @Column(name = "format", nullable = false, length = 10)
    public String format;

    @Column(name = "groups_json", nullable = false, columnDefinition = "text")
    public String groupsJson;

    @Column(name = "channel", nullable = false, length = 100)
    public String channel;

    @Column(name = "active", nullable = false)
    public boolean active;

    @Column(name = "next_run_at")
    public Instant nextRunAt;

    @Column(name = "created_by", nullable = false, length = 200)
    public String createdBy;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;
}
