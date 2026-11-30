package tech.integrall.archboard.core.painel.destino;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.permissao.Action;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.ResourceRef;
import tech.integrall.archboard.core.permissao.ResourceType;

/**
 * {@code GET /release-targets} (ADR-023): consulta o {@link TargetDirectory} do hospedeiro para quem pode
 * publicar. Sem diretório, a resposta é vazia. O limite pedido fica entre 1 e {@link #MAX_LIMIT}.
 */
public final class ReleaseTargetSearch {

    /** Limite padrão quando o cliente não informa. */
    public static final int DEFAULT_LIMIT = 20;
    /** Teto da resposta: protege o diretório do hospedeiro de consultas grandes. */
    public static final int MAX_LIMIT = 100;

    private final Optional<TargetDirectory> directory;
    private final PermissionEvaluator permissions;

    public ReleaseTargetSearch(Optional<TargetDirectory> directory, PermissionEvaluator permissions) {
        this.directory = Objects.requireNonNull(directory, "directory");
        this.permissions = Objects.requireNonNull(permissions, "permissions");
    }

    public List<TargetOption> search(Scope scope, TargetKind kind, String query, Integer limit) {
        if (!permissions.can(scope, Action.PUBLISH, ResourceRef.collection(ResourceType.DASHBOARD))) {
            throw new PermissionDeniedException(Action.PUBLISH.name(), ResourceType.DASHBOARD.name());
        }
        int n = limit == null ? DEFAULT_LIMIT : Math.max(1, Math.min(MAX_LIMIT, limit));
        String q = query == null ? "" : query.strip();
        return directory.map(d -> List.copyOf(d.search(scope, Objects.requireNonNull(kind, "kind"), q, n)))
                .map(l -> l.size() > n ? l.subList(0, n) : l)
                .orElse(List.of());
    }
}
