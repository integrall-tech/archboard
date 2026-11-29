package tech.integrall.archboard.archbase.arquitetura;

import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.arquitetura.RegrasDeArquitetura;

class ArquiteturaArchbaseTest {

    private static final String PACOTE = "tech.integrall.archboard.archbase";

    @Test
    void naoLePropriedadeForaDoCatalogo() {
        RegrasDeArquitetura.semLeituraDePropriedadeSolta(PACOTE).check(RegrasDeArquitetura.classesDeProducao(PACOTE));
    }
}
