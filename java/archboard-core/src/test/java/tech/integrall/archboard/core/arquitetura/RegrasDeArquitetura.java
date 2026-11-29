package tech.integrall.archboard.core.arquitetura;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import java.util.Set;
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
                        "javax.sql..",
                        "tools.jackson..",
                        "com.fasterxml.jackson.annotation..",
                        pacote + "..")
                .because("archboard-core depende só do JDK e do Jackson e não conhece os outros módulos (ADR-016, RFC-001)")
                .allowEmptyShould(true);
    }

    /** Chamadas que leem configuração por fora do catálogo. */
    private static final DescribedPredicate<JavaMethodCall> LEITURA_SOLTA = new DescribedPredicate<>(
            "lê propriedade, variável de ambiente ou Environment") {
        @Override
        public boolean test(JavaMethodCall call) {
            String owner = call.getTargetOwner().getFullName();
            String name = call.getName();
            return (owner.equals("java.lang.System") && Set.of("getProperty", "getProperties", "getenv").contains(name))
                    || (Set.of("java.lang.Integer", "java.lang.Long", "java.lang.Boolean").contains(owner)
                    && Set.of("getInteger", "getLong", "getBoolean").contains(name))
                    || owner.startsWith("org.springframework.core.env.")
                    || owner.equals("org.springframework.boot.context.properties.bind.Binder");
        }
    };

    /**
     * Nenhuma leitura de configuração fora do catálogo (ADR-015, item 1; tarefa 5.5): nem
     * {@code System.getenv}, nem {@code Environment}, nem {@code @Value} ou {@code @ConfigurationProperties}.
     *
     * @param permitidas nomes completos das classes que podem ler: só a que lê o catálogo
     */
    public static ArchRule semLeituraDePropriedadeSolta(String pacote, String... permitidas) {
        Set<String> nomes = Set.of(permitidas);
        DescribedPredicate<JavaClass> permitida = new DescribedPredicate<>("lê o catálogo") {
            @Override
            public boolean test(JavaClass c) {
                return nomes.contains(c.getFullName());
            }
        };
        return noClasses()
                .that().resideInAPackage(pacote + "..").and(DescribedPredicate.not(permitida))
                .should().callMethodWhere(LEITURA_SOLTA)
                .orShould().dependOnClassesThat().haveFullyQualifiedName("org.springframework.beans.factory.annotation.Value")
                .orShould().dependOnClassesThat()
                .haveFullyQualifiedName("org.springframework.boot.context.properties.ConfigurationProperties")
                .because("o que varia é parâmetro do catálogo e só o catálogo lê configuração (ADR-015)")
                .allowEmptyShould(true);
    }
}
