package tech.integrall.archboard.rest;

import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.exibicao.CreatedDisplayLink;
import tech.integrall.archboard.core.painel.exibicao.DisplayLink;
import tech.integrall.archboard.core.painel.exibicao.DisplayLinkException;
import tech.integrall.archboard.core.painel.exibicao.DisplayLinkService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Gestão dos links de exibição de uma publicação (ADR-024, item 6), por quem pode publicar o painel. Só
 * traduz HTTP; a regra está em {@link DisplayLinkService}. O token só aparece na resposta da criação.
 */
@ArchBoardApi
@RestController
public class DisplayLinkController {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    /** Link na lista: nunca o token nem o hash. */
    public record DisplayLinkView(String id, String dashboardId, String releaseId, String name, Map<String, Object> attributes,
                                  Instant expiresAt, Instant createdAt, String createdBy, Instant revokedAt, String revokedBy,
                                  Instant lastUsedAt, String status) {
    }

    private final DisplayLinkService links;

    public DisplayLinkController(DisplayLinkService links) {
        this.links = links;
    }

    /** Corpo: {@code {"name", "validityDays", "attributes": {"vendedorId": 42}}}. */
    @PostMapping("/dashboards/{id}/releases/{releaseId}/display-links")
    public ResponseEntity<Map<String, Object>> create(Scope scope, @PathVariable("id") String id,
                                                      @PathVariable("releaseId") String releaseId, @RequestBody JsonNode body) {
        String name = body.path("name").isString() ? body.path("name").asString() : null;
        if (!body.path("validityDays").isIntegralNumber()) {
            throw new DisplayLinkException(DisplayLinkException.REQUEST_INVALID, Map.of("field", "validityDays"));
        }
        JsonNode attrs = body.get("attributes");
        if (attrs != null && !attrs.isNull() && !attrs.isObject()) {
            throw new DisplayLinkException(DisplayLinkException.REQUEST_INVALID, Map.of("field", "attributes"));
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> atributos = attrs == null || attrs.isNull() ? Map.of() : MAPPER.convertValue(attrs, Map.class);
        CreatedDisplayLink criado = links.create(scope, id, releaseId, name, atributos, body.path("validityDays").asInt());
        Map<String, Object> resposta = new LinkedHashMap<>(MAPPER.convertValue(view(criado.link(), criado.link().createdAt()), Map.class));
        resposta.put("token", criado.token());
        return ResponseEntity.created(URI.create("dashboards/" + id + "/releases/" + releaseId + "/display-links/" + criado.link().id()))
                .header("Cache-Control", "no-store").body(resposta);
    }

    @GetMapping("/dashboards/{id}/releases/{releaseId}/display-links")
    public List<DisplayLinkView> list(Scope scope, @PathVariable("id") String id, @PathVariable("releaseId") String releaseId) {
        Instant agora = Instant.now();
        return links.list(scope, id, releaseId).stream().map(l -> view(l, agora)).toList();
    }

    @DeleteMapping("/dashboards/{id}/releases/{releaseId}/display-links/{linkId}")
    public ResponseEntity<Void> revoke(Scope scope, @PathVariable("id") String id, @PathVariable("releaseId") String releaseId,
                                       @PathVariable("linkId") String linkId) {
        links.revoke(scope, id, releaseId, linkId);
        return ResponseEntity.noContent().build();
    }

    static DisplayLinkView view(DisplayLink l, Instant agora) {
        return new DisplayLinkView(l.id(), l.dashboardId(), l.releaseId(), l.name(), l.attributes(), l.expiresAt(), l.createdAt(),
                l.createdBy(), l.revokedAt(), l.revokedBy(), l.lastUsedAt(), l.status(agora).name());
    }
}
