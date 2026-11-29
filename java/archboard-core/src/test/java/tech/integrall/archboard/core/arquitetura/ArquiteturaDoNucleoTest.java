package tech.integrall.archboard.core.arquitetura;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import tech.integrall.archboard.core.arquitetura.amostra.LePropriedadeSolta;
import tech.integrall.archboard.core.arquitetura.amostra.UsaArchbase;
import tech.integrall.archboard.core.arquitetura.amostra.UsaSpring;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;

class ArquiteturaDoNucleoTest {

    private static final String PACOTE = "tech.integrall.archboard.core";

    private final JavaClasses producao = RegrasDeArquitetura.classesDeProducao(PACOTE);

    @Test
    void nucleoNaoUsaArchbase() {
        RegrasDeArquitetura.semArchbase(PACOTE).check(producao);
    }

    @Test
    void nucleoNaoUsaSpring() {
        RegrasDeArquitetura.semSpring(PACOTE).check(producao);
    }

    @Test
    void nucleoUsaSoJdkEJackson() {
        RegrasDeArquitetura.soJdkEJackson(PACOTE).check(producao);
    }

    @Test
    void nucleoNaoLePropriedadeForaDoCatalogo() {
        RegrasDeArquitetura.semLeituraDePropriedadeSolta(PACOTE).check(producao);
    }

    @Test
    void regraAcusaLeituraDePropriedadeSolta() {
        JavaClasses amostra = new ClassFileImporter().importClasses(LePropriedadeSolta.class);
        assertThatThrownBy(() -> RegrasDeArquitetura.semLeituraDePropriedadeSolta(PACOTE).check(amostra))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("getenv");
    }

    // As regras acima passam também com o módulo vazio. Os testes abaixo provam que elas acusam a
    // violação, usando classes de amostra que existem só no código de teste.

    @Test
    void regraAcusaUsoDeArchbase() {
        JavaClasses amostra = new ClassFileImporter().importClasses(UsaArchbase.class);
        assertThatThrownBy(() -> RegrasDeArquitetura.semArchbase(PACOTE).check(amostra))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("br.com.archbase");
    }

    @Test
    void regraAcusaUsoDeSpring() {
        JavaClasses amostra = new ClassFileImporter().importClasses(UsaSpring.class);
        assertThatThrownBy(() -> RegrasDeArquitetura.semSpring(PACOTE).check(amostra))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("org.springframework");
    }

    @Test
    void regraAcusaDependenciaForaDoJdkEJackson() {
        JavaClasses amostra = new ClassFileImporter().importClasses(UsaSpring.class);
        assertThatThrownBy(() -> RegrasDeArquitetura.soJdkEJackson(PACOTE).check(amostra))
                .isInstanceOf(AssertionError.class);
    }
}
