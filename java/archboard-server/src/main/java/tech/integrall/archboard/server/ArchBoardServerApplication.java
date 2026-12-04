package tech.integrall.archboard.server;

import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.escopo.ScopeResolver;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;

/**
 * Modo serviço do ArchBoard (ADR-005, ADR-027): o starter com o banco do ArchBoard, o escopo pelo JWT e a incorporação
 * por iframe. Só configura; a regra está no núcleo.
 */
@SpringBootApplication
public class ArchBoardServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(ArchBoardServerApplication.class, args);
    }

    @Bean
    EmbedTokens archBoardEmbedTokens(InstallationSettings installation) {
        return new EmbedTokens(installation.get(SettingsCatalog.EMBED_SIGNING_KEY), installation.get(SettingsCatalog.EMBED_TOKEN_TTL),
                Clock.systemUTC());
    }

    /** Escopo pelo JWT dos emissores de {@code server.jwt.issuers} e pelos tokens de incorporação (ADR-027). */
    @Bean
    ScopeResolver archBoardServerScopeResolver(InstallationSettings installation, EmbedTokens embed, DashboardStore dashboards) {
        return new JwtScopeResolver(installation.get(SettingsCatalog.SERVER_JWT_ISSUERS), installation.get(SettingsCatalog.SERVER_JWT_AUDIENCE))
                .withEmbed(embed, new AcessoDeIncorporacao(installation.get(SettingsCatalog.API_PATH), dashboards));
    }

    @Bean
    FilterRegistrationBean<CorpoRelivel> archBoardCorpoRelivel(InstallationSettings installation) {
        return new FilterRegistrationBean<>(new CorpoRelivel(installation.get(SettingsCatalog.API_PATH)));
    }

    @Bean
    FilterRegistrationBean<MolduraProibida> archBoardMolduraProibida() {
        return new FilterRegistrationBean<>(new MolduraProibida());
    }
}
