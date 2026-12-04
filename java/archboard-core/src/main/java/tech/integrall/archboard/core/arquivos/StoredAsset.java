package tech.integrall.archboard.core.arquivos;

import java.time.Instant;
import java.util.Objects;

/**
 * Um arquivo do repositório do tenant (imagem ou fonte), sem o conteúdo.
 *
 * @param name     nome original, só para mostrar; nunca vira caminho
 * @param sha256   resumo do conteúdo, em hexadecimal
 */
public record StoredAsset(String id, String name, String mediaType, long size, String sha256, Instant createdAt, String createdBy) {

    public StoredAsset {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(mediaType, "mediaType");
        Objects.requireNonNull(sha256, "sha256");
        Objects.requireNonNull(createdAt, "createdAt");
    }
}
