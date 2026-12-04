package tech.integrall.archboard.core.pacotes;

/**
 * Limites da leitura do pacote (ADR-012, adendo de 04/12/2026, item 4), dos parâmetros {@code packages.*} da instalação.
 *
 * @param maxCompressionRatio tamanho descompactado dividido pelo compactado, por entrada e no pacote inteiro
 */
public record PackageLimits(long maxSize, int maxEntries, long maxUncompressedSize, int maxCompressionRatio) {
}
