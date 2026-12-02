package tech.integrall.archboard.rest;

import java.util.concurrent.ScheduledExecutorService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tech.integrall.archboard.core.dados.DataRequest;
import tech.integrall.archboard.core.dados.stream.StreamService;
import tech.integrall.archboard.core.escopo.Scope;

/**
 * {@code GET /streams/{dataset}}: canal de tempo real de um widget (ADR-011, adendo, item 1). O escopo vem do
 * servidor, como em {@code /data}; o navegador só informa o painel ou a publicação e o widget.
 */
@ArchBoardApi
@RestController
public class StreamController {

    private final StreamService streams;
    private final ScheduledExecutorService agenda;

    public StreamController(StreamService streams, ScheduledExecutorService agenda) {
        this.streams = streams;
        this.agenda = agenda;
    }

    @GetMapping(value = "/streams/{dataset}", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(Scope scope, @PathVariable("dataset") String dataset,
                             @RequestParam(value = "releaseId", required = false) String releaseId,
                             @RequestParam(value = "dashboardId", required = false) String dashboardId,
                             @RequestParam(value = "widgetId", required = false) String widgetId,
                             @RequestHeader(value = "Last-Event-ID", required = false) String lastEventId) {
        DataRequest pedido = new DataRequest(releaseId, dashboardId, widgetId, dataset, null);
        return CanalSse.abrir(agenda, viewer -> streams.open(scope, pedido, CanalSse.ultimoEvento(lastEventId), viewer));
    }

    /** Prévia de um dataset stream gravado, para quem gere datasets (RFC-002, seção 4.1). */
    @GetMapping(value = "/datasets/{dataset}/preview-stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter preview(Scope scope, @PathVariable("dataset") String dataset,
                              @RequestHeader(value = "Last-Event-ID", required = false) String lastEventId) {
        return CanalSse.abrir(agenda, viewer -> streams.preview(scope, dataset, CanalSse.ultimoEvento(lastEventId), viewer));
    }
}
