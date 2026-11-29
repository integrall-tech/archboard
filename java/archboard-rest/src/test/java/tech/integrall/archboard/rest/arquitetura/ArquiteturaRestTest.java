package tech.integrall.archboard.rest.arquitetura;

import tech.integrall.archboard.core.arquitetura.RegrasDeArquitetura;
import org.junit.jupiter.api.Test;

class ArquiteturaRestTest {

    private static final String PACOTE = "tech.integrall.archboard.rest";

    @Test
    void naoUsaArchbase() {
        RegrasDeArquitetura.semArchbase(PACOTE).check(RegrasDeArquitetura.classesDeProducao(PACOTE));
    }

    @Test
    void naoLePropriedadeForaDoCatalogo() {
        RegrasDeArquitetura.semLeituraDePropriedadeSolta(PACOTE).check(RegrasDeArquitetura.classesDeProducao(PACOTE));
    }
}
