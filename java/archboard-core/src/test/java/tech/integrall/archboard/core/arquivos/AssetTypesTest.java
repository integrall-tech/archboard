package tech.integrall.archboard.core.arquivos;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** Tipo pelo conteúdo (RFC-003, seção 4): imagens e fontes aceitas; SVG, HTML e o resto, não. */
class AssetTypesTest {

    static byte[] b(int... v) {
        byte[] out = new byte[Math.max(v.length, 12)];
        for (int i = 0; i < v.length; i++) {
            out[i] = (byte) v[i];
        }
        return out;
    }

    @Test
    void reconheceOsAceitos() {
        assertThat(AssetTypes.detect(b(0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A))).contains(AssetTypes.PNG);
        assertThat(AssetTypes.detect(b(0xFF, 0xD8, 0xFF, 0xE0))).contains(AssetTypes.JPEG);
        assertThat(AssetTypes.detect(b('R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'))).contains(AssetTypes.WEBP);
        assertThat(AssetTypes.detect(b('w', 'O', 'F', '2'))).contains(AssetTypes.WOFF2);
        assertThat(AssetTypes.detect(b('w', 'O', 'F', 'F'))).contains(AssetTypes.WOFF);
        assertThat(AssetTypes.detect(b(0, 1, 0, 0))).contains(AssetTypes.TTF);
    }

    @Test
    void recusaSvgHtmlGifEOutros() {
        for (String texto : new String[] {"<svg xmlns=\"http://www.w3.org/2000/svg\"/>", "<?xml version=\"1.0\"?><svg/>",
                "<html><script>x</script></html>", "GIF89a......", "%PDF-1.7....", "RIFF....AVI "}) {
            assertThat(AssetTypes.detect(texto.getBytes(StandardCharsets.UTF_8))).as(texto).isEmpty();
        }
        assertThat(AssetTypes.detect(new byte[] {1, 2})).isEmpty();
        assertThat(AssetTypes.detect(null)).isEmpty();
    }
}
