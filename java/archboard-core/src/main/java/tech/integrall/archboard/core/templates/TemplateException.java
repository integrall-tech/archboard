package tech.integrall.archboard.core.templates;

import java.util.Map;
import tech.integrall.archboard.core.erro.ArchBoardException;

/** Recusa de template, com código estável. */
public final class TemplateException extends ArchBoardException {

    /** Arquivo de template do produto fora do formato ({@code archboard-template}); 500 na subida. */
    public static final String FILE_INVALID = "template.file.invalid";
    /** Template do produto não pode ser apagado; 403. */
    public static final String READ_ONLY = "template.read-only";
    /** Nome vazio ou longo demais; 400. */
    public static final String NAME_INVALID = "template.name.invalid";
    /** Miniatura que não é PNG, JPEG ou WebP, ou acima de {@code assets.max-size}; 400. */
    public static final String THUMBNAIL_INVALID = "template.thumbnail.invalid";
    /** Instalação sem onde guardar templates do tenant; 501. */
    public static final String STORE_UNAVAILABLE = "template.store.unavailable";

    public TemplateException(String code, Map<String, Object> params) {
        super(code, params);
    }
}
