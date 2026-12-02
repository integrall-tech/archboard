package tech.integrall.archboard.rest;

import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tech.integrall.archboard.core.dados.DataService;
import tech.integrall.archboard.core.dados.catalogo.DatasetService;
import tech.integrall.archboard.core.dados.conexao.ConnectionService;
import tech.integrall.archboard.core.dados.conexao.ConnectionView;
import tech.integrall.archboard.core.dados.execucao.DataQueryException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.permissao.Action;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.ResourceRef;
import tech.integrall.archboard.core.permissao.ResourceType;
import tools.jackson.databind.JsonNode;

/**
 * Catálogo de datasets e conexões (RFC-001, seção 5; tarefa 6.2).
 *
 * <ul>
 *   <li>{@code /datasets}: listar, ler, gravar, excluir, invalidar cache;</li>
 *   <li>{@code /platform/datasets/{chave}}: gravar dataset da plataforma ({@code PLATFORM_ADMIN});</li>
 *   <li>{@code /connections}: listar, ler, gravar, excluir. A senha entra e nunca sai.</li>
 * </ul>
 */
@ArchBoardApi
@RestController
public class DatasetController {

    private final DatasetService datasets;
    private final ConnectionService connections;
    private final DataService data;
    private final PermissionEvaluator permissions;

    public DatasetController(DatasetService datasets, ConnectionService connections, DataService data,
                             PermissionEvaluator permissions) {
        this.datasets = datasets;
        this.connections = connections;
        this.data = data;
        this.permissions = permissions;
    }

    @GetMapping("/datasets")
    public List<Views.DatasetView> list(Scope scope) {
        boolean full = canManage(scope);
        return datasets.list(scope).stream().map(e -> Views.dataset(e, full)).toList();
    }

    @GetMapping("/datasets/{key}")
    public Views.DatasetView get(Scope scope, @PathVariable("key") String key) {
        return Views.dataset(datasets.get(scope, key), canManage(scope));
    }

    /** Corpo: a definição do dataset (RFC-002, seção 2); a chave do corpo é a do caminho. */
    @PutMapping("/datasets/{key}")
    public Views.DatasetView save(Scope scope, @PathVariable("key") String key, @RequestBody JsonNode body) {
        requireSameKey(key, body);
        datasets.save(scope, body);
        return Views.dataset(datasets.get(scope, key), true);
    }

    @DeleteMapping("/datasets/{key}")
    public ResponseEntity<Void> delete(Scope scope, @PathVariable("key") String key) {
        datasets.delete(scope, key);
        return ResponseEntity.noContent().build();
    }

    /** Invalida o cache do dataset no tenant (RFC-002, seção 6). */
    /** Prévia do dataset gravado, para quem gere datasets (RFC-002, seção 4.1). Corpo: {@code {"params": {...}}}. */
    @PostMapping("/datasets/{key}/preview")
    public tech.integrall.archboard.core.dados.DataResponse preview(Scope scope, @PathVariable("key") String key,
                                                                   @RequestBody(required = false) JsonNode body) {
        return data.preview(scope, key, body == null ? null : body.get("params"));
    }

    @PostMapping("/datasets/{key}/cache/invalidate")
    public ResponseEntity<Void> invalidate(Scope scope, @PathVariable("key") String key) {
        data.invalidate(scope, key);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/platform/datasets/{key}")
    public Views.DatasetView savePlatform(Scope scope, @PathVariable("key") String key, @RequestBody JsonNode body) {
        requireSameKey(key, body);
        datasets.savePlatform(scope, body);
        return Views.dataset(datasets.get(scope, key), true);
    }

    @GetMapping("/connections")
    public List<ConnectionView> connections(Scope scope) {
        return connections.list(scope);
    }

    @GetMapping("/connections/{key}")
    public ConnectionView connection(Scope scope, @PathVariable("key") String key) {
        return connections.get(scope, key);
    }

    /**
     * Corpo: {@code {"kind", "url", "username", "secretName", "secret"}} (ADR-025); o antigo, {@code {"type": "sql",
     * "jdbcUrl", "username", "password"}}, continua aceito. A chave é a do caminho.
     */
    @PutMapping("/connections/{key}")
    public ConnectionView saveConnection(Scope scope, @PathVariable("key") String key, @RequestBody JsonNode body) {
        requireSameKey(key, body);
        return connections.save(scope, body);
    }

    @DeleteMapping("/connections/{key}")
    public ResponseEntity<Void> deleteConnection(Scope scope, @PathVariable("key") String key) {
        connections.delete(scope, key);
        return ResponseEntity.noContent().build();
    }

    private boolean canManage(Scope scope) {
        return permissions.can(scope, Action.MANAGE_DATASETS, ResourceRef.collection(ResourceType.DATASET));
    }

    private static void requireSameKey(String key, JsonNode body) {
        if (body == null || !body.isObject()) {
            throw new DataQueryException(DataQueryException.REQUEST_INVALID, Map.of("field", "body"));
        }
        if (body.has("key") && !key.equals(body.path("key").asString())) {
            throw new DataQueryException(DataQueryException.REQUEST_INVALID, Map.of("field", "key"));
        }
        ((tools.jackson.databind.node.ObjectNode) body).put("key", key);
    }
}
