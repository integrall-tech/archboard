package tech.integrall.archboard.core.arquivos;

import java.util.Map;
import tech.integrall.archboard.core.erro.ArchBoardException;

/** Recusa do repositório de arquivos, com código estável. */
public final class AssetException extends ArchBoardException {

    /** Tipo fora dos aceitos (inclusive SVG); 415. */
    public static final String TYPE_NOT_ALLOWED = "asset.type.not-allowed";
    /** Acima de {@code assets.max-size}; 413. */
    public static final String TOO_LARGE = "asset.too-large";
    /** Arquivo vazio ou sem nome; 400. */
    public static final String INVALID = "asset.invalid";
    /** Instalação sem repositório de arquivos (hospedeiro sem banco do ArchBoard e sem loja própria); 501. */
    public static final String STORE_UNAVAILABLE = "asset.store.unavailable";

    public AssetException(String code, Map<String, Object> params) {
        super(code, params);
    }
}
