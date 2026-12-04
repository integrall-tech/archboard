package tech.integrall.archboard.core.incorporacao;

import java.util.Map;
import tech.integrall.archboard.core.erro.ArchBoardException;

/** Recusa da incorporação por iframe (ADR-027, item 5, e adendo da D.5), com código estável. */
public final class EmbedException extends ArchBoardException {

    /** Sem {@code embed.signing-key} (ou com menos de 32 bytes) na instalação; 501. */
    public static final String UNAVAILABLE = "embed.unavailable";
    /** Pedido sem {@code releaseId} nem {@code slot}, ou com os dois; 400. */
    public static final String TARGET_INVALID = "embed.target.invalid";
    /** Token de incorporação usado fora da publicação alvo ou numa rota que ele não abre; 403. */
    public static final String OUT_OF_TARGET = "embed.out-of-target";

    public EmbedException(String code, Map<String, Object> params) {
        super(code, params);
    }
}
