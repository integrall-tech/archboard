package tech.integrall.archboard.core.arquitetura;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Regras de dependência entre módulos (ADR-003, ADR-016, tarefa 1.2).
 *
 * <p>Ficam no test-jar do núcleo para que jpa, rest e starter usem as mesmas regras. O
 * maven-enforcer barra a dependência declarada no pom; estas regras barram o uso no código, inclusive
 * por classe que chegue ao classpath por outro caminho.
 */
public final class RegrasDeArquitetura {

    public static final String PACOTE_BASE = "tech.integrall.archboard";

    private RegrasDeArquitetura() {
    }

    /** Classes de produção de um módulo, sem as de teste. */
    public static JavaClasses classesDeProducao(String pacote) {
        return new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_JARS)
                .importPackages(pacote);
    }

    /** Nenhuma classe do pacote usa Archbase. Vale para core, jpa, rest e starter. */
    public static ArchRule semArchbase(String pacote) {
        return noClasses()
                .that().resideInAPackage(pacote + "..")
                .should().dependOnClassesThat().resideInAPackage("br.com.archbase..")
                .because("Archbase entra só em archboard-archbase (ADR-003)")
                .allowEmptyShould(true);
    }

    /** Nenhuma classe do pacote usa Spring. Vale para o núcleo. */
    public static ArchRule semSpring(String pacote) {
        return noClasses()
                .that().resideInAPackage(pacote + "..")
                .should().dependOnClassesThat().resideInAPackage("org.springframework..")
                .because("archboard-core não depende de Spring (ADR-003)")
                .allowEmptyShould(true);
    }

    /** O núcleo usa só o JDK, o Jackson e as próprias classes (ADR-016). */
    public static ArchRule soJdkEJackson(String pacote) {
        return classes()
                .that().resideInAPackage(pacote + "..")
                .should().onlyDependOnClassesThat().resideInAnyPackage(
                        "java..",
                        "javax.crypto..",
                        "tools.jackson..",
                        "com.fasterxml.jackson.annotation..",
                        pacote + "..")
                .because("archboard-core depende só do JDK e do Jackson e não conhece os outros módulos (ADR-016, RFC-001)")
                .allowEmptyShould(true);
    }
}
