package tech.integrall.archboard.rest;

import java.net.URI;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tech.integrall.archboard.core.arquivos.AssetTypes;
import tech.integrall.archboard.core.erro.NotFoundException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.templates.AppliedTemplate;
import tech.integrall.archboard.core.templates.DashboardTemplate;
import tech.integrall.archboard.core.templates.TemplateException;
import tech.integrall.archboard.core.templates.TemplateService;
import tech.integrall.archboard.core.templates.TemplateSummary;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Templates (RFC-004, seção 4). Só traduz HTTP; a regra está em {@link TemplateService}. */
@ArchBoardApi
@RestController
public class TemplateController {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    /** Template com o documento, para a prévia. */
    public record TemplateView(String id, String source, String name, String category, JsonNode document, Instant createdAt,
                               String createdBy) {
    }

    /** Resultado de aplicar: o painel novo e o relatório de datasets. */
    public record AppliedView(Views.DashboardView dashboard, List<String> presentDatasets, List<String> missingDatasets) {
    }

    private final TemplateService templates;

    public TemplateController(TemplateService templates) {
        this.templates = templates;
    }

    @GetMapping("/templates")
    public List<TemplateSummary> list(Scope scope) {
        return templates.list(scope);
    }

    @GetMapping("/templates/{id}")
    public TemplateView get(Scope scope, @PathVariable("id") String id) {
        return view(templates.get(scope, id));
    }

    @GetMapping("/templates/{id}/thumbnail")
    public ResponseEntity<byte[]> thumbnail(Scope scope, @PathVariable("id") String id) {
        byte[] bytes = templates.thumbnail(scope, id).orElseThrow(() -> new NotFoundException("template.thumbnail", id));
        String type = AssetTypes.detect(bytes).orElse(MediaType.APPLICATION_OCTET_STREAM_VALUE);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(type)).cacheControl(CacheControl.noCache().cachePrivate())
                .header("X-Content-Type-Options", "nosniff").header("Content-Security-Policy", "default-src 'none'; sandbox")
                .body(bytes);
    }

    /** Corpo opcional: {@code {"name": "Painel novo"}}. */
    @PostMapping("/templates/{id}/apply")
    public ResponseEntity<AppliedView> apply(Scope scope, @PathVariable("id") String id, @RequestBody(required = false) JsonNode body) {
        String name = body != null && body.path("name").isString() ? body.path("name").asString() : null;
        AppliedTemplate a = templates.apply(scope, id, name);
        return ResponseEntity.created(URI.create("dashboards/" + a.dashboard().id()))
                .body(new AppliedView(Views.dashboard(a.dashboard()), a.presentDatasets(), a.missingDatasets()));
    }

    /** Corpo: {@code {"dashboardId", "name", "category", "thumbnail": "<base64 de PNG, JPEG ou WebP>"}}. */
    @PostMapping("/templates")
    public ResponseEntity<TemplateView> save(Scope scope, @RequestBody JsonNode body) {
        byte[] thumb = null;
        if (body.path("thumbnail").isString()) {
            try {
                thumb = Base64.getDecoder().decode(body.path("thumbnail").asString());
            } catch (IllegalArgumentException e) {
                throw new TemplateException(TemplateException.THUMBNAIL_INVALID, Map.of("limit", 0));
            }
        }
        DashboardTemplate t = templates.saveFromDashboard(scope, text(body, "dashboardId"), text(body, "name"), text(body, "category"), thumb);
        return ResponseEntity.created(URI.create("templates/" + t.id())).body(view(t));
    }

    @DeleteMapping("/templates/{id}")
    public ResponseEntity<Void> delete(Scope scope, @PathVariable("id") String id) {
        templates.delete(scope, id);
        return ResponseEntity.noContent().build();
    }

    private static TemplateView view(DashboardTemplate t) {
        return new TemplateView(t.id(), t.source(), t.name(), t.category(), MAPPER.readTree(t.documentJson()), t.createdAt(), t.createdBy());
    }

    private static String text(JsonNode body, String field) {
        JsonNode n = body.get(field);
        return n != null && n.isString() ? n.asString() : null;
    }
}
