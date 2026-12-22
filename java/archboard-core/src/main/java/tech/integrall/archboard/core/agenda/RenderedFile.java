package tech.integrall.archboard.core.agenda;

import java.util.Objects;

/**
 * Arquivo desenhado.
 *
 * @param bytes       conteúdo
 * @param contentType tipo, como {@code image/png} ou {@code application/pdf}
 */
public record RenderedFile(byte[] bytes, String contentType) {

    public RenderedFile {
        Objects.requireNonNull(bytes, "bytes");
        Objects.requireNonNull(contentType, "contentType");
    }

    @Override
    public String toString() {
        return "RenderedFile[" + contentType + ", " + bytes.length + " bytes]";
    }
}
