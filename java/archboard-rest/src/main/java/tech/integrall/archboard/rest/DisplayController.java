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

    private final DisplayLinkService links;
    private final DataService data;
    private final tech.integrall.archboard.core.dados.stream.StreamService streams;
    private final java.util.concurrent.ScheduledExecutorService agenda;
    private final tech.integrall.archboard.core.configuracao.TenantSettings settings;
    private final tech.integrall.archboard.core.arquivos.AssetService assets;

    public DisplayController(DisplayLinkService links, DataService data,
                             tech.integrall.archboard.core.dados.stream.StreamService streams,
                             java.util.concurrent.ScheduledExecutorService agenda,
                             tech.integrall.archboard.core.configuracao.TenantSettings settings,
                             tech.integrall.archboard.core.arquivos.AssetService assets) {
        this.links = links;
        this.data = data;
        this.streams = streams;
        this.agenda = agenda;
        this.settings = settings;
        this.assets = assets;
    }

    /** Imagem de um widget {@code image} da publicação do link (RFC-003, seção 4.1); outros arquivos, 404. */
    @GetMapping("/display/assets/{id}")
    public ResponseEntity<byte[]> asset(@RequestHeader(value = "Authorization", required = false) String authorization,
                                        @org.springframework.web.bind.annotation.PathVariable("id") String id) {
        DisplaySession sessao = sessao(authorization);
        String doc = links.release(sessao).documentJson();
        tech.integrall.archboard.core.arquivos.StoredAsset a = assets.infoForDisplay(sessao.scope(), doc, id);
        return AssetController.conteudo(a, assets.contentForDisplay(sessao.scope(), doc, id), CacheControl.noStore());
    }

    /** Parâmetros do visualizador para o telão (ADR-024, adendo de 03/12/2026): os do tenant do link. */
    @GetMapping("/display/settings")
    public ResponseEntity<Map<String, JsonNode>> settings(@RequestHeader(value = "Authorization", required = false) String authorization) {
        DisplaySession sessao = sessao(authorization);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(settings.effectiveForDisplay(sessao.scope().tenantId()));
    }

    /** Tempo real no telão pelo link (ADR-024, adendo): a publicação e o escopo são os do link. */
    @GetMapping(value = "/display/streams/{dataset}", produces = org.springframework.http.MediaType.TEXT_EVENT_STREAM_VALUE)
    public org.springframework.web.servlet.mvc.method.annotation.SseEmitter stream(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @org.springframework.web.bind.annotation.PathVariable("dataset") String dataset,
            @org.springframework.web.bind.annotation.RequestParam(value = "widgetId", required = false) String widgetId,
            @RequestHeader(value = "Last-Event-ID", required = false) String lastEventId) {
        DisplaySession sessao = sessao(authorization);
        DashboardRelease release = links.release(sessao);
        return CanalSse.abrir(agenda, viewer -> streams.openForDisplay(sessao.scope(), release.id(), release.documentJson(),
                widgetId, dataset, CanalSse.ultimoEvento(lastEventId), viewer));
    }

    @GetMapping("/display/release")
    public ResponseEntity<Views.ReleaseView> release(@RequestHeader(value = "Authorization", required = false) String authorization) {
        DisplaySession sessao = sessao(authorization);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Views.release(links.release(sessao), true));
    }

    /** Corpo: {@code {"widgetId", "dataset", "params"}}; a publicação é a do link. */
    @PostMapping("/display/data")
    public ResponseEntity<DataResponse> query(@RequestHeader(value = "Authorization", required = false) String authorization,
                                              @RequestBody JsonNode body) {
        DisplaySession sessao = sessao(authorization);
        DashboardRelease release = links.release(sessao);
        DataResponse resposta = data.queryForDisplay(sessao.scope(), release.id(), release.documentJson(),
                new DataRequest(text(body, "releaseId"), text(body, "dashboardId"), text(body, "widgetId"), text(body, "dataset"),
                        body.get("params")));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(resposta);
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
