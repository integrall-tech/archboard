package tech.integrall.archboard.core.pacotes;

import java.util.Map;
import tech.integrall.archboard.core.erro.ArchBoardException;

/** Recusa de pacote (ADR-012, adendo de 04/12/2026; ADR-028), com código estável. O pacote é recusado inteiro. */
public final class PackageException extends ArchBoardException {

    /** Acima de {@code packages.max-size}; 413. */
    public static final String TOO_LARGE = "package.too-large";
    /** Mais entradas que {@code packages.max-entries}; 400. */
    public static final String TOO_MANY_ENTRIES = "package.entries";
    /** Descompactado acima de {@code packages.max-uncompressed-size}; 400. */
    public static final String UNCOMPRESSED_TOO_LARGE = "package.uncompressed-too-large";
    /** Entrada acima de {@code packages.max-compression-ratio}; 400. */
    public static final String COMPRESSION_RATIO = "package.compression-ratio";
    /** Caminho absoluto, com {@code ..}, repetido ou fora de manifest.json, dashboards/, datasets/ e assets/; 400. */
    public static final String PATH_INVALID = "package.path.invalid";
    /** Arquivo de recurso que não é imagem PNG, JPEG ou WebP nem fonte WOFF2, WOFF ou TTF (SVG incluído); 400. */
    public static final String TYPE_NOT_ALLOWED = "package.type.not-allowed";
    /** ZIP ilegível, JSON inválido ou manifesto que não bate com os arquivos; 400. */
    public static final String INVALID = "package.invalid";
    /** {@code formatVersion} maior que a suportada; 400, com {@code supported} e {@code editorVersion}. */
    public static final String FORMAT_UNSUPPORTED = "package.format.unsupported";
    /** {@code packages.export-enabled} ou {@code packages.import-enabled} desligado no tenant; 403. */
    public static final String DISABLED = "package.disabled";
    /** Instalação sem {@code PackageImportStore} (ADR-028, item 3); 501. */
    public static final String IMPORT_UNAVAILABLE = "package.import.unavailable";
    /** Painel do pacote fora do esquema ou de versão mais nova; 422, com as violações e o arquivo em {@code entry}. */
    public static final String DASHBOARD_INVALID = "package.dashboard.invalid";
    /** Escolha ausente ou fora de {@code copy}, {@code replace} e {@code skip} para um painel em conflito; 400. */
    public static final String CHOICE_INVALID = "package.choice.invalid";

    public PackageException(String code, Map<String, Object> params) {
        super(code, params);
    }
}
