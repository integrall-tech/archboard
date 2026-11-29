package tech.integrall.archboard.exemplo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Hospedeiro de exemplo: um produto Spring Boot que embarca o ArchBoard pelo starter (RFC-001, seção 6).
 * O hospedeiro fornece o {@code ScopeResolver}, a conexão do ERP e um {@code DatasetProvider}; o resto
 * vem do starter.
 */
@SpringBootApplication
public class ExemploApplication {

    public static void main(String[] args) {
        SpringApplication.run(ExemploApplication.class, args);
    }
}
