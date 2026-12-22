package tech.integrall.archboard.core.permissao;

import static tech.integrall.archboard.core.permissao.Roles.DASH_ADMIN;
import static tech.integrall.archboard.core.permissao.Roles.DASH_AUTHOR;
import static tech.integrall.archboard.core.permissao.Roles.DASH_PUBLISHER;
import static tech.integrall.archboard.core.permissao.Roles.DASH_VIEWER;
import static tech.integrall.archboard.core.permissao.Roles.DATASET_ADMIN;
import static tech.integrall.archboard.core.permissao.Roles.PLATFORM_ADMIN;

import tech.integrall.archboard.core.escopo.Scope;

/**
 * {@link PermissionEvaluator} padrão, pela tabela de papéis da RFC-001, seção 4.
 *
 * <ul>
 *   <li>{@code DASH_VIEWER}: ver publicações;</li>
 *   <li>{@code DASH_AUTHOR}: ver e editar painéis, ver datasets do catálogo, ver publicações;</li>
 *   <li>{@code DASH_PUBLISHER}: o do autor, mais publicar;</li>
 *   <li>{@code DATASET_ADMIN}: gerir datasets e conexões do tenant;</li>
 *   <li>{@code DASH_ADMIN}: tudo acima, mais os parâmetros do tenant;</li>
 *   <li>{@code PLATFORM_ADMIN}: recursos da plataforma e datasets.</li>
 * </ul>
 *
 * <p>Duas regras ficam fora daqui, de propósito: o destino de cada publicação ({@code release_target}),
 * conferido por quem lê a publicação, e quem cria datasets conforme {@code datasets.authoring}, conferido
 * pelo catálogo de datasets com o parâmetro do tenant.
 */
public final class RolePermissionEvaluator implements PermissionEvaluator {

    @Override
    public boolean can(Scope scope, Action action, ResourceRef resource) {
        if (scope.hasRole(DASH_ADMIN) && action != Action.MANAGE_PLATFORM) {
            return true;
        }
        return switch (action) {
            case VIEW -> switch (resource.type()) {
                case RELEASE -> any(scope, DASH_VIEWER, DASH_AUTHOR, DASH_PUBLISHER);
                case DASHBOARD, DATASET -> any(scope, DASH_AUTHOR, DASH_PUBLISHER, DATASET_ADMIN, PLATFORM_ADMIN);
                case CONNECTION -> any(scope, DATASET_ADMIN, PLATFORM_ADMIN);
                case SETTINGS, PLATFORM -> any(scope, PLATFORM_ADMIN);
            };
            case QUERY -> resource.type() == ResourceType.DATASET
                    && any(scope, DASH_VIEWER, DASH_AUTHOR, DASH_PUBLISHER, DATASET_ADMIN, PLATFORM_ADMIN);
            case EDIT -> resource.type() == ResourceType.DASHBOARD && any(scope, DASH_AUTHOR, DASH_PUBLISHER);
            case PUBLISH -> resource.type() == ResourceType.DASHBOARD && any(scope, DASH_PUBLISHER);
            // Enviar é distribuir a publicação (ADR-031, item 10).
            case SCHEDULE -> resource.type() == ResourceType.DASHBOARD && any(scope, DASH_PUBLISHER);
            case MANAGE_DATASETS -> (resource.type() == ResourceType.DATASET || resource.type() == ResourceType.CONNECTION)
                    && any(scope, DATASET_ADMIN, PLATFORM_ADMIN);
            case MANAGE_SETTINGS -> false;
            case MANAGE_PLATFORM -> scope.hasRole(PLATFORM_ADMIN);
        };
    }

    private static boolean any(Scope scope, String... roles) {
        for (String role : roles) {
            if (scope.hasRole(role)) {
                return true;
            }
        }
        return false;
    }
}
