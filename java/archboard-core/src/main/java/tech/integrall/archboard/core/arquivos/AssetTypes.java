package tech.integrall.archboard.core.arquivos;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;

/**
 * Tipos de arquivo aceitos no repositório (RFC-003, seção 4; ADR-012, adendo de 04/12/2026, item 5), conferidos pelo
 * conteúdo, e não pela extensão nem pelo tipo que o navegador declara. SVG não é aceito: pode carregar script.
 */
public final class AssetTypes {

    public static final String PNG = "image/png";
    public static final String JPEG = "image/jpeg";
    public static final String WEBP = "image/webp";
    public static final String WOFF2 = "font/woff2";
    public static final String WOFF = "font/woff";
    public static final String TTF = "font/ttf";

    /** Todos os tipos aceitos. */
    public static final Set<String> ALLOWED = Set.of(PNG, JPEG, WEBP, WOFF2, WOFF, TTF);
    /** Os que o widget {@code image} pode mostrar. */
    public static final Set<String> IMAGES = Set.of(PNG, JPEG, WEBP);

    private AssetTypes() {
    }

    /** O tipo pelo começo do conteúdo; vazio quando não é um dos aceitos. */
    public static Optional<String> detect(byte[] b) {
        if (b == null || b.length < 4) {
            return Optional.empty();
        }
        if (starts(b, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
            return Optional.of(PNG);
        }
        if (starts(b, 0xFF, 0xD8, 0xFF)) {
            return Optional.of(JPEG);
        }
        if (b.length >= 12 && starts(b, 'R', 'I', 'F', 'F') && ascii(b, 8, 4).equals("WEBP")) {
            return Optional.of(WEBP);
        }
        if (starts(b, 'w', 'O', 'F', '2')) {
            return Optional.of(WOFF2);
        }
        if (starts(b, 'w', 'O', 'F', 'F')) {
            return Optional.of(WOFF);
        }
        // TrueType: versão 1.0 (00 01 00 00) ou a marca "true" das fontes da Apple.
        if (starts(b, 0x00, 0x01, 0x00, 0x00) || starts(b, 't', 'r', 'u', 'e')) {
            return Optional.of(TTF);
        }
        return Optional.empty();
    }

    private static boolean starts(byte[] b, int... prefix) {
        if (b.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if ((b[i] & 0xFF) != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private static String ascii(byte[] b, int from, int len) {
        return new String(Arrays.copyOfRange(b, from, from + len), StandardCharsets.US_ASCII);
    }
}
