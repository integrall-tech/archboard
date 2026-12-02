package tech.integrall.archboard.core.dados.stream;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.dados.DataRequest;
import tech.integrall.archboard.core.dados.DataService;
import tech.integrall.archboard.core.erro.ArchBoardException;
import tech.integrall.archboard.core.escopo.Scope;

/**
 * Canal de tempo real de um widget (ADR-011 e adendo): confere o pedido como a chamada de dados (o widget existe
 * no painel ou na publicação e usa o dataset, com permissão de consultá-lo), abre o espectador no
 * {@link StreamHub} e audita a abertura ({@code data.stream}). O transporte (SSE) é da camada REST.
 */
public final class StreamService {

    public static final String AUDIT_TYPE = "data.stream";

    private final DataService data;
    private final StreamHub hub;
    private final AuditSink audit;
    private final Clock clock;

    public StreamService(DataService data, StreamHub hub, AuditSink audit, Clock clock) {
        this.data = Objects.requireNonNull(data, "data");
        this.hub = Objects.requireNonNull(hub, "hub");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * @param request     {@code releaseId} ou {@code dashboardId}, {@code widgetId} e {@code dataset}; sem parâmetros
     * @param lastEventId último evento recebido, na retomada; ou {@code null}
     */
    public StreamHub.Handle open(Scope scope, DataRequest request, Long lastEventId, StreamHub.Viewer viewer) {
        return abrir(scope, request, null, lastEventId, viewer);
    }

    /**
     * Canal pelo link de exibição (ADR-024, adendo): a publicação é a do link e o escopo é o fixo dele.
     *
     * @param releaseId    publicação do link
     * @param documentJson documento dessa publicação
     */
    public StreamHub.Handle openForDisplay(Scope scope, String releaseId, String documentJson, String widgetId, String dataset,
                                           Long lastEventId, StreamHub.Viewer viewer) {
        return abrir(scope, new DataRequest(releaseId, null, widgetId, dataset, null), documentJson, lastEventId, viewer);
    }

    /**
     * Prévia de um dataset {@code stream} para quem gere datasets (RFC-002, seção 4.1): a assinatura compartilhada,
     * com o escopo de quem pede; auditada como {@code data.preview}.
     */
    public StreamHub.Handle preview(Scope scope, String dataset, Long lastEventId, StreamHub.Viewer viewer) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("dataset", dataset);
        details.put("preview", true);
        try {
            DataService.StreamTarget alvo = data.resolveStreamPreview(scope, dataset);
            StreamHub.Handle h = hub.open(scope.tenantId(), alvo.definition(), alvo.binding(), lastEventId, viewer);
            details.put("result", "ok");
            return h;
        } catch (ArchBoardException e) {
            details.put("result", e.code());
            throw e;
        } finally {
            audit.record(new AuditEvent(DataService.PREVIEW_AUDIT_TYPE, scope.tenantId(), scope.userId(), clock.instant(), "dataset",
                    dataset, details));
        }
    }

    private StreamHub.Handle abrir(Scope scope, DataRequest request, String documentoDoLink, Long lastEventId,
                                   StreamHub.Viewer viewer) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("dataset", request.dataset());
        details.put("dashboardId", request.dashboardId() != null ? request.dashboardId() : request.releaseId());
        details.put("widgetId", request.widgetId());
        if (documentoDoLink != null) {
            details.put("display", true);
        }
        try {
            DataService.StreamTarget alvo = data.resolveStream(scope, request, documentoDoLink);
            StreamHub.Handle h = hub.open(scope.tenantId(), alvo.definition(), alvo.binding(), lastEventId, viewer);
            details.put("result", "ok");
            return h;
        } catch (ArchBoardException e) {
            details.put("result", e.code());
            throw e;
        } catch (RuntimeException e) {
            details.put("result", "error");
            throw e;
        } finally {
            audit.record(new AuditEvent(AUDIT_TYPE, scope.tenantId(), scope.userId(), clock.instant(), "dataset",
                    request.dataset(), details));
        }
    }
}
