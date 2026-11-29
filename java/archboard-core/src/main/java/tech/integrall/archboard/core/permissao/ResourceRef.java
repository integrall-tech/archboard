package tech.integrall.archboard.core.permissao;

import java.util.Objects;

/**
 * Recurso alvo de uma ação.
 *
 * @param type tipo do recurso
 * @param id   identificador, ou {@code null} para a coleção (por exemplo, criar um painel)
 */
public record ResourceRef(ResourceType type, String id) {

    public ResourceRef {
        Objects.requireNonNull(type, "type");
    }

    public static ResourceRef of(ResourceType type, String id) {
        return new ResourceRef(type, id);
    }

    public static ResourceRef collection(ResourceType type) {
        return new ResourceRef(type, null);
    }
}
