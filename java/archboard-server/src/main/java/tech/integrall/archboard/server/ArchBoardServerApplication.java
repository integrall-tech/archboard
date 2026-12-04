package tech.integrall.archboard.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.escopo.ScopeResolver;

/**
 * Modo serviço do ArchBoard (ADR-005, ADR-027): o starter com o banco do ArchBoard e o escopo pelo JWT. Só configura;
 * a regra está no núcleo.
 */
@SpringBootApplication
public class ArchBoardServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(ArchBoardServerApplication.class, args);
    }

    /** Escopo pelo JWT dos emissores de {@code server.jwt.issuers} (ADR-027, item 1). */
    @Bean
    ScopeResolver archBoardServerScopeResolver(InstallationSettings installation) {
        return new JwtScopeResolver(installation.get(SettingsCatalog.SERVER_JWT_ISSUERS), installation.get(SettingsCatalog.SERVER_JWT_AUDIENCE));
    }
}
