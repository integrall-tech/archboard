package tech.integrall.archboard.jpa.entidade;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;

/** Linha do histórico de envios (ADR-031), na tabela {@code dashboard_delivery}. Sem conteúdo. */
@Entity
@Table(name = "dashboard_delivery")
@IdClass(TenantKey.class)
public class DeliveryEntity {

    @Id
    @Column(name = "tenant_id", nullable = false, length = 100)
    public String tenantId;

    @Id
    @Column(name = "id", nullable = false, length = 100)
    public String id;

    @Column(name = "schedule_id", nullable = false, length = 100)
    public String scheduleId;

    @Column(name = "occurrence", nullable = false)
    public Instant occurrence;

    @Column(name = "started_at", nullable = false)
    public Instant startedAt;

    @Column(name = "finished_at", nullable = false)
    public Instant finishedAt;

    @Column(name = "release_id", length = 100)
    public String releaseId;

    @Column(name = "release_number")
    public Integer releaseNumber;

    @Column(name = "group_id", length = 200)
    public String groupId;

    @Column(name = "recipients", nullable = false)
    public int recipients;

    @Column(name = "attempt", nullable = false)
    public int attempt;

    @Column(name = "status", nullable = false, length = 10)
    public String status;

    @Column(name = "error_code", length = 200)
    public String errorCode;

    @Column(name = "render_key", length = 64, columnDefinition = "char(64)")
    public String renderKey;

    @Column(name = "retry_at")
    public Instant retryAt;

    @Column(name = "detail_code", length = 100)
    public String detailCode;
}
