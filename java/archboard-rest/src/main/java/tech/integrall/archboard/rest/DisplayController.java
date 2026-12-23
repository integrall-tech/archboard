package tech.integrall.archboard.rest;

import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tech.integrall.archboard.core.dados.DataRequest;
import tech.integrall.archboard.core.dados.DataResponse;
import tech.integrall.archboard.core.dados.DataService;
import tech.integrall.archboard.core.painel.armazenamento.DashboardRelease;
import tech.integrall.archboard.core.painel.exibicao.DisplayLinkException;
import tech.integrall.archboard.core.painel.exibicao.DisplayLinkService;
import tech.integrall.archboard.core.painel.exibicao.DisplaySession;
import tools.jackson.databind.JsonNode;

/**
 * Exibição de telão pelo link (ADR-024, item 7): {@code GET /display/release} e {@code POST /display/data},
 * autenticados só pelo cabeçalho {@code Authorization: Display <token>}. Não recebem {@code Scope}: o escopo é
 * o fixo do link, e o {@code ScopeResolver} do hospedeiro não é chamado. Respostas sem cache.
 */
@ArchBoardApi
@RestController
public class DisplayController {

    static final String SCHEME = "Display ";
    /** Tíquete de desenho do envio agendado (ADR-031, item 6): só release, settings, data e streams. */
    static final String RENDER_SCHEME = "Render ";

    /** O que a chamada pode ver: o escopo e a publicação, do link de telão ou do tíquete de desenho. */
    private record Exibicao(tech.integrall.archboard.core.escopo.Scope scope, DashboardRelease release) {
    }

    private final DisplayLinkService links;
    private final DataService data;
    private final tech.integrall.archboard.core.dados.stream.StreamService streams;
    private final java.util.concurrent.ScheduledExecutorService agenda;
    private final tech.integrall.archboard.core.configuracao.TenantSettings settings;
    private final tech.integrall.archboard.core.arquivos.AssetService assets;
    private final tech.integrall.archboard.core.agenda.RenderTicketService tickets;
    private final tech.integrall.archboard.core.painel.armazenamento.DashboardStore dashboards;

    public DisplayController(DisplayLinkService links, DataService data,
                             tech.integrall.archboard.core.dados.stream.StreamService streams,
                             java.util.concurrent.ScheduledExecutorService agenda,
                             tech.integrall.archboard.core.configuracao.TenantSettings settings,
                             tech.integrall.archboard.core.arquivos.AssetService assets) {
        this(links, data, streams, agenda, settings, assets, null, null);
    }

    public DisplayController(DisplayLinkService links, DataService data,
                             tech.integrall.archboard.core.dados.stream.StreamService streams,
                             java.util.concurrent.ScheduledExecutorService agenda,
                             tech.integrall.archboard.core.configuracao.TenantSettings settings,
                             tech.integrall.archboard.core.arquivos.AssetService assets,
                             tech.integrall.archboard.core.agenda.RenderTicketService tickets,
                             tech.integrall.archboard.core.painel.armazenamento.DashboardStore dashboards) {
        this.tickets = tickets;
        this.dashboards = dashboards;
        this.links = links;
        this.data = data;
        this.streams = streams;
        this.agenda = agenda;
        this.settings = settings;
        this.assets = assets;
    }

    /**
     * Imagem de um widget {@code image} da publicação do link ou do tíquete de desenho (RFC-003, seção 4.1; ADR-031,
     * adendo de 22/12/2026, item 3); outros arquivos, 404.
     */
    @GetMapping("/display/assets/{id}")
    public ResponseEntity<byte[]> asset(@RequestHeader(value = "Authorization", required = false) String authorization,
                                        @org.springframework.web.bind.annotation.PathVariable("id") String id) {
        Exibicao e = exibicao(authorization);
        String doc = e.release().documentJson();
        tech.integrall.archboard.core.arquivos.StoredAsset a = assets.infoForDisplay(e.scope(), doc, id);
        return AssetController.conteudo(a, assets.contentForDisplay(e.scope(), doc, id), CacheControl.noStore());
    }

    /** Parâmetros do visualizador para o telão (ADR-024, adendo de 03/12/2026): os do tenant do link. */
    @GetMapping("/display/settings")
    public ResponseEntity<Map<String, JsonNode>> settings(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Exibicao e = exibicao(authorization);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(settings.effectiveForDisplay(e.scope().tenantId()));
    }

    /** Tempo real no telão pelo link (ADR-024, adendo): a publicação e o escopo são os do link. */
    @GetMapping(value = "/display/streams/{dataset}", produces = org.springframework.http.MediaType.TEXT_EVENT_STREAM_VALUE)
    public org.springframework.web.servlet.mvc.method.annotation.SseEmitter stream(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @org.springframework.web.bind.annotation.PathVariable("dataset") String dataset,
            @org.springframework.web.bind.annotation.RequestParam(value = "widgetId", required = false) String widgetId,
            @RequestHeader(value = "Last-Event-ID", required = false) String lastEventId) {
        Exibicao e = exibicao(authorization);
        DashboardRelease release = e.release();
        return CanalSse.abrir(agenda, viewer -> streams.openForDisplay(e.scope(), release.id(), release.documentJson(),
                widgetId, dataset, CanalSse.ultimoEvento(lastEventId), viewer));
    }

    @GetMapping("/display/release")
    public ResponseEntity<Views.ReleaseView> release(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Exibicao e = exibicao(authorization);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Views.release(e.release(), true));
    }

    /** Corpo: {@code {"widgetId", "dataset", "params"}}; a publicação é a do link. */
    @PostMapping("/display/data")
    public ResponseEntity<DataResponse> query(@RequestHeader(value = "Authorization", required = false) String authorization,
                                              @RequestBody JsonNode body) {
        Exibicao e = exibicao(authorization);
        DashboardRelease release = e.release();
        DataResponse resposta = data.queryForDisplay(e.scope(), release.id(), release.documentJson(),
                new DataRequest(text(body, "releaseId"), text(body, "dashboardId"), text(body, "widgetId"), text(body, "dataset"),
                        body.get("params")));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(resposta);
    }

    /** Link de telão ({@code Display}) ou tíquete de desenho ({@code Render}). */
    private Exibicao exibicao(String authorization) {
        if (authorization != null && authorization.regionMatches(true, 0, RENDER_SCHEME, 0, RENDER_SCHEME.length())) {
            if (tickets == null || dashboards == null) {
                throw new tech.integrall.archboard.core.erro.UnauthenticatedException();
            }
            tech.integrall.archboard.core.agenda.RenderTicket t = tickets.resolve(authorization.substring(RENDER_SCHEME.length()).strip())
                    .orElseThrow(tech.integrall.archboard.core.erro.UnauthenticatedException::new);
            DashboardRelease release = dashboards.release(t.tenantId(), t.releaseId())
                    .orElseThrow(tech.integrall.archboard.core.erro.UnauthenticatedException::new);
            return new Exibicao(t.scope(), release);
        }
        DisplaySession sessao = sessao(authorization);
        return new Exibicao(sessao.scope(), links.release(sessao));
    }

    private DisplaySession sessao(String authorization) {
        if (authorization == null || !authorization.startsWith(SCHEME)) {
            throw new DisplayLinkException(DisplayLinkException.INVALID, Map.of());
        }
        return links.authenticate(authorization.substring(SCHEME.length()));
    }

    private static String text(JsonNode body, String field) {
        JsonNode n = body.get(field);
        return n != null && n.isString() ? n.asString() : null;
    }
}
