package tech.integrall.archboard.rest;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tech.integrall.archboard.core.dados.execucao.DataQueryException;
import tech.integrall.archboard.core.erro.NotFoundException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.armazenamento.ReleaseTarget;
import tools.jackson.databind.JsonNode;

/**
 * Painéis, versões e publicações (RFC-001, seção 5; tarefa 6.1). Só traduz HTTP: as regras estão em
 * {@link DashboardService}.
 *
 * <ul>
 *   <li>{@code /dashboards}: listar, criar, ler, salvar rascunho, excluir, duplicar;</li>
 *   <li>{@code /dashboards/{id}/versions}: listar, criar, ler, restaurar;</li>
 *   <li>{@code /dashboards/{id}/releases}: publicar, listar, reverter;</li>
 *   <li>{@code /releases/{id}}: ler para exibição; {@code /releases?slot=}: a do slot para o usuário.</li>
 * </ul>
 */
@ArchBoardApi
@RestController
@RequestMapping
public class DashboardController {

    private final DashboardService dashboards;

    public DashboardController(DashboardService dashboards) {
        this.dashboards = dashboards;
    }

    // ---------------------------------------------------------------------------------------------
    // Painéis

    @GetMapping("/dashboards")
    public List<Views.DashboardSummary> list(Scope scope) {
        return dashboards.listing(scope).stream().map(Views::summary).toList();
    }

    /** Corpo: o documento do painel. Campos desconhecidos são preservados. */
    @PostMapping("/dashboards")
    public ResponseEntity<Views.DashboardView> create(Scope scope, @RequestBody String document) {
        var created = dashboards.create(scope, document);
        return ResponseEntity.created(URI.create("dashboards/" + created.id())).eTag(created.revision())
                .body(Views.dashboard(created));
    }

    /** Devolve a revisão do rascunho em {@code ETag}, para a gravação otimista (ADR-023). */
    @GetMapping("/dashboards/{id}")
    public ResponseEntity<Views.DashboardView> get(Scope scope, @PathVariable("id") String id) {
        var draft = dashboards.get(scope, id);
        return ResponseEntity.ok().eTag(draft.revision()).body(Views.dashboard(draft));
    }

    /**
     * Com {@code If-Match}, grava só se a revisão for a atual; senão responde 409 {@code dashboard.conflict}
     * (ADR-023). Sem o cabeçalho, grava como antes.
     */
    @PutMapping("/dashboards/{id}")
    public ResponseEntity<Views.DashboardView> saveDraft(Scope scope, @PathVariable("id") String id,
                                                         @RequestHeader(value = "If-Match", required = false) String ifMatch,
                                                         @RequestBody String document) {
        var saved = dashboards.saveDraft(scope, id, document, revision(ifMatch));
        return ResponseEntity.ok().eTag(saved.revision()).body(Views.dashboard(saved));
    }

    /** Revisão de um {@code If-Match}: sem aspas e sem o prefixo de validador fraco. {@code *} vale qualquer. */
    static String revision(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank() || ifMatch.strip().equals("*")) {
            return null;
        }
        String v = ifMatch.strip();
        if (v.startsWith("W/")) {
            v = v.substring(2);
        }
        if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
            v = v.substring(1, v.length() - 1);
        }
        return v;
    }

    @DeleteMapping("/dashboards/{id}")
    public ResponseEntity<Void> delete(Scope scope, @PathVariable("id") String id) {
        dashboards.delete(scope, id);
        return ResponseEntity.noContent().build();
    }

    /** Corpo: {@code {"name": "..."}}; o nome da cópia vem de quem chama. */
    @PostMapping("/dashboards/{id}/duplicate")
    public ResponseEntity<Views.DashboardView> duplicate(Scope scope, @PathVariable("id") String id,
                                                         @RequestBody JsonNode body) {
        var copy = dashboards.duplicate(scope, id, requiredText(body, "name"));
        return ResponseEntity.created(URI.create("dashboards/" + copy.id())).body(Views.dashboard(copy));
    }

    // ---------------------------------------------------------------------------------------------
    // Versões

    @GetMapping("/dashboards/{id}/versions")
    public List<Views.VersionView> versions(Scope scope, @PathVariable("id") String id) {
        return dashboards.versions(scope, id).stream().map(v -> Views.version(v, false)).toList();
    }

    /** Corpo opcional: {@code {"label": "..."}}. */
    @PostMapping("/dashboards/{id}/versions")
    public ResponseEntity<Views.VersionView> createVersion(Scope scope, @PathVariable("id") String id,
                                                           @RequestBody(required = false) JsonNode body) {
        String label = body != null && body.path("label").isString() ? body.path("label").asString() : null;
        var v = dashboards.createVersion(scope, id, label);
        return ResponseEntity.created(URI.create("dashboards/" + id + "/versions/" + v.number())).body(Views.version(v, true));
    }

    @GetMapping("/dashboards/{id}/versions/{number}")
    public Views.VersionView version(Scope scope, @PathVariable("id") String id, @PathVariable("number") int number) {
        return Views.version(dashboards.version(scope, id, number), true);
    }

    @PostMapping("/dashboards/{id}/versions/{number}/restore")
    public Views.DashboardView restore(Scope scope, @PathVariable("id") String id, @PathVariable("number") int number) {
        return Views.dashboard(dashboards.restoreVersion(scope, id, number));
    }

    // ---------------------------------------------------------------------------------------------
    // Publicações

    @GetMapping("/dashboards/{id}/releases")
    public List<Views.ReleaseView> releases(Scope scope, @PathVariable("id") String id) {
        return dashboards.releases(scope, id).stream().map(r -> Views.release(r, false)).toList();
    }

    /** Corpo: {@code {"targets": [{"slot": "home.vendedor", "role": "VENDEDOR", "userId": null}]}}. */
    @PostMapping("/dashboards/{id}/releases")
    public ResponseEntity<Views.ReleaseView> publish(Scope scope, @PathVariable("id") String id,
                                                     @RequestBody(required = false) JsonNode body) {
        var r = dashboards.publish(scope, id, targets(body));
        return ResponseEntity.created(URI.create("releases/" + r.id())).body(Views.release(r, true));
    }

    @PostMapping("/dashboards/{id}/releases/{releaseId}/revert")
    public Views.DashboardView revert(Scope scope, @PathVariable("id") String id,
                                      @PathVariable("releaseId") String releaseId) {
        return Views.dashboard(dashboards.revert(scope, id, releaseId));
    }

    @GetMapping("/releases/{releaseId}")
    public Views.ReleaseView release(Scope scope, @PathVariable("releaseId") String releaseId) {
        return Views.release(dashboards.release(scope, releaseId), true);
    }

    /** A publicação que o hospedeiro mostra num slot para o usuário da requisição (RFC-004, seção 3). */
    @GetMapping(value = "/releases", params = "slot")
    public Views.ReleaseView releaseInSlot(Scope scope, @RequestParam("slot") String slot) {
        return dashboards.releaseInSlot(scope, slot).map(r -> Views.release(r, true))
                .orElseThrow(() -> new NotFoundException("release-slot", slot));
    }

    // ---------------------------------------------------------------------------------------------

    private static List<ReleaseTarget> targets(JsonNode body) {
        List<ReleaseTarget> targets = new ArrayList<>();
        if (body == null || body.get("targets") == null) {
            return targets;
        }
        if (!body.get("targets").isArray()) {
            throw new DataQueryException(DataQueryException.REQUEST_INVALID, Map.of("field", "targets"));
        }
        for (JsonNode t : body.get("targets")) {
            targets.add(new ReleaseTarget(optText(t, "slot"), optText(t, "role"), optText(t, "userId")));
        }
        return targets;
    }

    private static String optText(JsonNode n, String field) {
        return n.path(field).isString() && !n.path(field).asString().isBlank() ? n.path(field).asString() : null;
    }

    private static String requiredText(JsonNode body, String field) {
        String value = body == null ? null : optText(body, field);
        if (value == null) {
            throw new DataQueryException(DataQueryException.REQUEST_INVALID, Map.of("field", field));
        }
        return value;
    }
}
