package tech.integrall.archboard.render;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A limpeza do perfil temporário nunca falha o desenho (o Chromium pode ainda estar fechando). */
class LimpezaDoPerfilTest {

    @Test
    void apagaOPerfilInteiro(@TempDir Path base) throws Exception {
        Path perfil = Files.createDirectories(base.resolve("perfil/Default/Cache"));
        Files.writeString(perfil.resolve("a"), "x");
        Files.writeString(base.resolve("perfil/Default/Preferences"), "{}");
        ChromiumRenderer.deleteQuietly(base.resolve("perfil"));
        assertFalse(Files.exists(base.resolve("perfil")));
    }

    @Test
    void arquivosQueSomemOuAparecemDuranteALimpezaNaoDerrubamNada(@TempDir Path base) throws Exception {
        Path perfil = Files.createDirectories(base.resolve("perfil/Default"));
        AtomicBoolean fim = new AtomicBoolean();
        // Outro processo criando e apagando arquivos temporários no perfil, como o Chromium ao fechar.
        Thread chromium = new Thread(() -> {
            for (int i = 0; !fim.get(); i++) {
                try {
                    Path f = perfil.resolve(".tmp-" + i);
                    Files.writeString(f, "x");
                    Files.deleteIfExists(f);
                } catch (Exception e) {
                    // a pasta pode já ter sido apagada
                }
            }
        });
        chromium.start();
        try {
            for (int i = 0; i < 200; i++) {
                Files.writeString(perfil.resolve("f" + i), "x");
            }
            ChromiumRenderer.deleteQuietly(base.resolve("perfil"));
        } finally {
            fim.set(true);
            chromium.join();
        }
        ChromiumRenderer.deleteQuietly(base.resolve("perfil"));
        ChromiumRenderer.deleteQuietly(null);
        ChromiumRenderer.deleteQuietly(base.resolve("nao-existe"));
        assertFalse(Files.exists(base.resolve("perfil")));
    }
}
