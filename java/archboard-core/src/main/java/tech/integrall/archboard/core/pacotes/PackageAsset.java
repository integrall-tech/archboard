package tech.integrall.archboard.core.pacotes;

/** Arquivo de recurso do pacote ({@code assets/<id>.<ext>}), com o tipo conferido pelo conteúdo. */
public record PackageAsset(String path, String id, String mediaType, byte[] content) {
}
