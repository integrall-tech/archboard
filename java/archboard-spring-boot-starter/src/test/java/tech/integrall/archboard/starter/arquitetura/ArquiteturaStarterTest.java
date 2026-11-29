package tech.integrall.archboard.starter.arquitetura;

import tech.integrall.archboard.core.arquitetura.RegrasDeArquitetura;
import org.junit.jupiter.api.Test;

class ArquiteturaStarterTest {

    private static final String PACOTE = "tech.integrall.archboard.starter";

    @Test
    void naoUsaArchbase() {
        RegrasDeArquitetura.semArchbase(PACOTE).check(RegrasDeArquitetura.classesDeProducao(PACOTE));
    }

    @Test
    void soOCatalogoLeConfiguracao() {
        RegrasDeArquitetura.semLeituraDePropriedadeSolta(PACOTE, "tech.integrall.archboard.starter.CatalogoDaInstalacao")
                .check(RegrasDeArquitetura.classesDeProducao(PACOTE));
    }
}
