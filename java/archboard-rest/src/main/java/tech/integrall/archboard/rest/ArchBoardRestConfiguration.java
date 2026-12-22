package tech.integrall.archboard.rest;

import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerTypePredicate;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.escopo.ScopeResolver;
import tech.integrall.archboard.core.mensagem.Messages;

/**
 * Camada REST: controladores, escopo por requisição e erros. O caminho base vem do catálogo
 * ({@code archboard.api-path}), não de anotação com propriedade.
 */
@Configuration(proxyBeanMethods = false)
public class ArchBoardRestConfiguration {

    @Bean
    Messages archBoardMessages(InstallationSettings installation) {
        return new Messages(installation.get(SettingsCatalog.LOCALES), installation.get(SettingsCatalog.DEFAULT_LOCALE));
    }

    @Bean
    ArchBoardExceptionHandler archBoardExceptionHandler(Messages archBoardMessages,
            org.springframework.beans.factory.ObjectProvider<tech.integrall.archboard.core.permissao.AccessDeniedListener> denied) {
        return new ArchBoardExceptionHandler(archBoardMessages, denied.orderedStream().toList());
    }

    @Bean
    SettingsController archBoardSettingsController(TenantSettings settings,
            org.springframework.beans.factory.ObjectProvider<tech.integrall.archboard.core.assistente.AssistantService> assistants,
            org.springframework.beans.factory.ObjectProvider<tech.integrall.archboard.core.agenda.ScheduleService> schedules) {
        return new SettingsController(settings, assistants.getIfAvailable()).withSchedules(schedules.getIfAvailable());
    }

    @Bean
    AssistantController archBoardAssistantController(tech.integrall.archboard.core.assistente.AssistantService assistants,
            @org.springframework.beans.factory.annotation.Qualifier("archBoardAssistantExecutor") java.util.concurrent.ExecutorService executor) {
        return new AssistantController(assistants, executor);
    }

    @Bean
    DataController archBoardDataController(tech.integrall.archboard.core.dados.DataService data) {
        return new DataController(data);
    }

    @Bean
    DashboardController archBoardDashboardController(tech.integrall.archboard.core.painel.DashboardService dashboards) {
        return new DashboardController(dashboards);
    }

    @Bean
    ReleaseTargetController archBoardReleaseTargetController(
            tech.integrall.archboard.core.painel.destino.ReleaseTargetSearch search) {
        return new ReleaseTargetController(search);
    }

    @Bean
    DatasetController archBoardDatasetController(tech.integrall.archboard.core.dados.catalogo.DatasetService datasets,
                                                 tech.integrall.archboard.core.dados.conexao.ConnectionService connections,
                                                 tech.integrall.archboard.core.dados.DataService data,
                                                 tech.integrall.archboard.core.permissao.PermissionEvaluator permissions) {
        return new DatasetController(datasets, connections, data, permissions);
    }

    @Bean
    MeController archBoardMeController() {
        return new MeController();
    }

    @Bean
    PackageController archBoardPackageController(tech.integrall.archboard.core.pacotes.PackageService packages) {
        return new PackageController(packages);
    }

    @Bean
    TemplateController archBoardTemplateController(tech.integrall.archboard.core.templates.TemplateService templates) {
        return new TemplateController(templates);
    }

    @Bean
    AssetController archBoardAssetController(tech.integrall.archboard.core.arquivos.AssetService assets) {
        return new AssetController(assets);
    }

    @Bean
    DisplayLinkController archBoardDisplayLinkController(tech.integrall.archboard.core.painel.exibicao.DisplayLinkService links) {
        return new DisplayLinkController(links);
    }

    @Bean
    DisplayController archBoardDisplayController(tech.integrall.archboard.core.painel.exibicao.DisplayLinkService links,
                                                 tech.integrall.archboard.core.dados.DataService data,
                                                 tech.integrall.archboard.core.dados.stream.StreamService streams,
                                                 @org.springframework.beans.factory.annotation.Qualifier("archBoardStreamScheduler")
                                                 java.util.concurrent.ScheduledExecutorService agenda,
                                                 TenantSettings settings,
                                                 tech.integrall.archboard.core.arquivos.AssetService assets,
                                                 org.springframework.beans.factory.ObjectProvider<tech.integrall.archboard.core.agenda.RenderTicketService> tickets,
                                                 tech.integrall.archboard.core.painel.armazenamento.DashboardStore dashboards) {
        return new DisplayController(links, data, streams, agenda, settings, assets, tickets.getIfAvailable(), dashboards);
    }

    /** Agendas de envio (ADR-031). */
    @Bean
    ScheduleController archBoardScheduleController(tech.integrall.archboard.core.agenda.ScheduleService schedules) {
        return new ScheduleController(schedules);
    }

    @Bean
    StreamController archBoardStreamController(tech.integrall.archboard.core.dados.stream.StreamService streams,
                                               @org.springframework.beans.factory.annotation.Qualifier("archBoardStreamScheduler")
                                               java.util.concurrent.ScheduledExecutorService agenda) {
        return new StreamController(streams, agenda);
    }

    @Bean
    WebMvcConfigurer archBoardWebMvcConfigurer(InstallationSettings installation, ScopeResolver scopeResolver) {
        String apiPath = installation.get(SettingsCatalog.API_PATH);
        ScopeArgumentResolver scope = new ScopeArgumentResolver(scopeResolver);
        return new WebMvcConfigurer() {
            @Override
            public void configurePathMatch(PathMatchConfigurer configurer) {
                configurer.addPathPrefix(apiPath, HandlerTypePredicate.forAnnotation(ArchBoardApi.class));
            }

            @Override
            public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
                resolvers.add(scope);
            }
        };
    }
}
