package tech.integrall.archboard.jpa.arquitetura;

import tech.integrall.archboard.core.arquitetura.RegrasDeArquitetura;
import org.junit.jupiter.api.Test;

class ArquiteturaJpaTest {

    private static final String PACOTE = "tech.integrall.archboard.jpa";

    @Test
    void naoUsaArchbase() {
        RegrasDeArquitetura.semArchbase(PACOTE).check(RegrasDeArquitetura.classesDeProducao(PACOTE));
    }

    @Test
    void naoLePropriedadeForaDoCatalogo() {
        RegrasDeArquitetura.semLeituraDePropriedadeSolta(PACOTE).check(RegrasDeArquitetura.classesDeProducao(PACOTE));
    }
}
