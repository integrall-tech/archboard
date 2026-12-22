package tech.integrall.archboard.starter;

import java.time.Clock;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.SettingChangeListener;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.SettingsProvider;
import tech.integrall.archboard.core.configuracao.TenantSettingStore;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.DataService;
import tech.integrall.archboard.core.dados.cache.CacheStore;
import tech.integrall.archboard.core.dados.cache.InMemoryCacheStore;
import tech.integrall.archboard.core.dados.catalogo.DatasetService;
import tech.integrall.archboard.core.dados.catalogo.DatasetStore;
import tech.integrall.archboard.core.dados.conexao.ConnectionProbe;
import tech.integrall.archboard.core.dados.conexao.ConnectionService;
import tech.integrall.archboard.core.dados.conexao.ConnectionStore;
import tech.integrall.archboard.core.dados.definicao.DatasetType;
import tech.integrall.archboard.core.dados.execucao.ConnectionRegistry;
import tech.integrall.archboard.core.dados.execucao.DatasetProvider;
import tech.integrall.archboard.core.dados.execucao.ProviderDatasetExecutor;
import tech.integrall.archboard.core.dados.execucao.SqlDatasetExecutor;
import tech.integrall.archboard.core.dados.execucao.StaticDatasetExecutor;
import tech.integrall.archboard.core.escopo.ScopeResolver;
import tech.integrall.archboard.core.seguranca.AesGcmSecretCipher;
import tech.integrall.archboard.core.seguranca.SecretCipher;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.jpa.ArchBoardPersistence;
import tech.integrall.archboard.jpa.JpaAuditSink;
import tech.integrall.archboard.jpa.JpaConnectionStore;
import tech.integrall.archboard.jpa.JpaDatasetStore;
import tech.integrall.archboard.jpa.PooledConnectionRegistry;
import tech.integrall.archboard.jpa.JpaDashboardStore;
import tech.integrall.archboard.jpa.JpaTenantSettingStore;
import tech.integrall.archboard.rest.ArchBoardRestConfiguration;

/**
 * Autoconfiguração do modo embarcado (ADR-002; tarefas 3.5 e 5.x). Só monta as peças do núcleo: nenhuma
 * regra de negócio aqui.
 *
 * <p>Cada interface de extensão tem implementação padrão substituível por um bean do hospedeiro, exceto
 * o {@link ScopeResolver}, que o hospedeiro tem de fornecer.
 */
@AutoConfiguration(afterName = "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
public class ArchBoardAutoConfiguration {

    /** Marca de que o escopo está configurado. Sem {@link ScopeResolver}, o contexto não sobe. */
    public record ScopeResolverConfigured(ScopeResolver resolver) {
    }

    @Bean
    ScopeResolverConfigured archBoardScopeResolverConfigured(ObjectProvider<ScopeResolver> resolver) {
        ScopeResolver found = resolver.getIfUnique();
        if (found == null) {
            throw new MissingScopeResolverException();
        }
        return new ScopeResolverConfigured(found);
    }

    /** Parâmetros de instalação, lidos do catálogo; erro de configuração impede a subida. */
    @Bean
    InstallationSettings archBoardInstallationSettings(Environment environment) {
        return CatalogoDaInstalacao.ler(environment);
    }

    @Bean
    @ConditionalOnMissingBean
    PermissionEvaluator archBoardPermissionEvaluator() {
        return new RolePermissionEvaluator();
    }

    @Bean
    @ConditionalOnMissingBean
    DashboardFormat archBoardDashboardFormat() {
        return new DashboardFormat();
    }

    @Bean
    @ConditionalOnMissingBean
    SettingsProvider archBoardSettingsProvider(TenantSettingStore store, InstallationSettings installation,
                                               ObjectProvider<Clock> clock) {
        return new DefaultSettingsProvider(store, installation, clock.getIfAvailable(Clock::systemUTC));
    }

    @Bean
    @ConditionalOnMissingBean
    TenantSettings archBoardTenantSettings(SettingsProvider provider, InstallationSettings installation,
                                           PermissionEvaluator permissions, AuditSink audit,
                                           ObjectProvider<SettingChangeListener> listeners, ObjectProvider<Clock> clock,
                                           ObjectProvider<ConnectionStore> connectionStore) {
        // assistant.connection só aponta para conexão llm do tenant (ADR-026, adendo, item 7).
        java.util.List<tech.integrall.archboard.core.configuracao.SettingValidator> validators = new java.util.ArrayList<>();
        ConnectionStore cs = connectionStore.getIfAvailable();
        if (cs != null) {
            validators.add(new tech.integrall.archboard.core.assistente.AssistantConnectionValidator(cs));
        }
        return new TenantSettings(provider, installation, permissions, audit, clock.getIfAvailable(Clock::systemUTC),
                listeners.orderedStream().toList(), validators);
    }

    @Bean
    @ConditionalOnMissingBean
    DashboardService archBoardDashboardService(ScopeResolverConfigured scope, DashboardStore store,
                                               PermissionEvaluator permissions, AuditSink audit,
                                               DashboardFormat format, TenantSettings settings,
                                               DatasetService datasets, ObjectProvider<Clock> clock) {
        return new DashboardService(store, permissions, audit, format, settings, clock.getIfAvailable(Clock::systemUTC),
                java.util.List.of(datasets));
    }

    // ---------------------------------------------------------------------------------------------
    // Dados

    /** Cifra padrão com {@code archboard.secrets.master-key}; sem a chave, criar conexão com senha é recusado. */
    @Bean
    @ConditionalOnMissingBean
    SecretCipher archBoardSecretCipher(InstallationSettings installation) {
        return new AesGcmSecretCipher(installation.get(SettingsCatalog.SECRETS_MASTER_KEY));
    }

    /** Destinos de publicação pelo {@code TargetDirectory} do hospedeiro, se houver (ADR-023). */
    @Bean
    @ConditionalOnMissingBean
    tech.integrall.archboard.core.painel.destino.ReleaseTargetSearch archBoardReleaseTargetSearch(
            ObjectProvider<tech.integrall.archboard.core.painel.destino.TargetDirectory> directory,
            PermissionEvaluator permissions) {
        return new tech.integrall.archboard.core.painel.destino.ReleaseTargetSearch(
                java.util.Optional.ofNullable(directory.getIfAvailable()), permissions);
    }

    @Bean
    @ConditionalOnMissingBean
    CacheStore archBoardCacheStore(ObjectProvider<Clock> clock) {
        return new InMemoryCacheStore(clock.getIfAvailable(Clock::systemUTC));
    }

    @Bean
    @ConditionalOnMissingBean
    ConnectionProbe archBoardConnectionProbe() {
        return ConnectionProbe.driverManager();
    }

    @Bean
    @ConditionalOnMissingBean
    DatasetService archBoardDatasetService(DatasetStore store, ObjectProvider<DatasetProvider> providers,
                                           ConnectionRegistry connections, PermissionEvaluator permissions,
                                           TenantSettings settings, AuditSink audit, ObjectProvider<Clock> clock,
                                           ObjectProvider<ConnectionStore> connectionStore) {
        // Dataset numa conexão llm é recusado (ADR-026, adendo, item 7).
        return new DatasetService(store, providers.orderedStream().toList(), connections, permissions, settings, audit,
                clock.getIfAvailable(Clock::systemUTC), connectionStore.getIfAvailable());
    }

    /** Política das chamadas de saída: hosts permitidos e endereços privados (ADR-025). DNS do JDK por padrão. */
    @Bean
    @ConditionalOnMissingBean
    tech.integrall.archboard.core.dados.saida.OutboundPolicy archBoardOutboundPolicy(TenantSettings settings,
            ObjectProvider<tech.integrall.archboard.core.dados.saida.HostResolver> resolver) {
        return new tech.integrall.archboard.core.dados.saida.OutboundPolicy(settings,
                resolver.getIfAvailable(() -> tech.integrall.archboard.core.dados.saida.HostResolver.SYSTEM));
    }

    @Bean
    @ConditionalOnMissingBean
    ConnectionService archBoardConnectionService(ConnectionStore store, SecretCipher cipher, ConnectionProbe probe,
                                                 ConnectionRegistry registry, PermissionEvaluator permissions,
                                                 TenantSettings settings, AuditSink audit, ObjectProvider<Clock> clock,
                                                 tech.integrall.archboard.core.dados.saida.OutboundPolicy outbound) {
        java.util.List<java.util.function.BiConsumer<String, String>> listeners = registry instanceof PooledConnectionRegistry p
                ? java.util.List.of(p::evict) : java.util.List.of();
        return new ConnectionService(store, cipher, probe, permissions, settings, audit,
                clock.getIfAvailable(Clock::systemUTC), listeners, outbound);
    }

    @Bean
    @ConditionalOnMissingBean
    DataService archBoardDataService(DashboardService dashboards, DashboardFormat format, DatasetService catalog,
                                     ConnectionRegistry connections, ObjectProvider<DatasetProvider> providers,
                                     PermissionEvaluator permissions, TenantSettings settings, CacheStore cache,
                                     AuditSink audit, InstallationSettings installation, ObjectProvider<Clock> clock,
                                     ConnectionStore connectionStore, SecretCipher cipher,
                                     tech.integrall.archboard.core.dados.saida.OutboundPolicy outbound) {
        var executors = java.util.Map.of(
                DatasetType.SQL, new SqlDatasetExecutor(connections, installation.get(SettingsCatalog.DATA_MAX_LIST_SIZE)),
                DatasetType.STATIC, new StaticDatasetExecutor(),
                DatasetType.PROVIDER, new ProviderDatasetExecutor(providers.orderedStream().toList()),
                DatasetType.HTTP, new tech.integrall.archboard.core.dados.http.HttpDatasetExecutor(connectionStore, cipher, outbound, settings));
        return new DataService(dashboards, format, catalog, executors, permissions, settings, cache, audit,
                clock.getIfAvailable(Clock::systemUTC));
    }

    /** Links de exibição de telão (ADR-024). */
    @Bean
    @ConditionalOnMissingBean
    tech.integrall.archboard.core.painel.exibicao.DisplayLinkService archBoardDisplayLinkService(
            ObjectProvider<tech.integrall.archboard.core.painel.exibicao.DisplayLinkStore> store, DashboardStore dashboards,
            PermissionEvaluator permissions, TenantSettings settings, AuditSink audit, ObjectProvider<Clock> clock) {
        // Sem loja de links (hospedeiro com as próprias lojas), a funcionalidade fica desligada, sem impedir a subida.
        return new tech.integrall.archboard.core.painel.exibicao.DisplayLinkService(
                store.getIfAvailable(() -> tech.integrall.archboard.core.painel.exibicao.DisplayLinkStore.UNAVAILABLE), dashboards,
                permissions, settings, audit, clock.getIfAvailable(Clock::systemUTC));
    }

    /**
     * Envio agendado (ADR-031): disponível só com {@code schedule.available}, {@code schedule.enabled} no tenant e as
     * interfaces do hospedeiro ({@code RecipientDirectory}, {@code UserScopeResolver}, ao menos um {@code DeliveryChannel}
     * e um {@code DashboardRenderer}). Sem elas, as rotas respondem {@code schedule.unavailable}.
     */
    @Bean
    @ConditionalOnMissingBean
    tech.integrall.archboard.core.agenda.ScheduleAvailability archBoardScheduleAvailability(TenantSettings settings,
            ObjectProvider<tech.integrall.archboard.core.agenda.RecipientDirectory> directory,
            ObjectProvider<tech.integrall.archboard.core.agenda.UserScopeResolver> users,
            ObjectProvider<tech.integrall.archboard.core.agenda.DeliveryChannel> channels,
            ObjectProvider<tech.integrall.archboard.core.agenda.DashboardRenderer> renderer) {
        return new tech.integrall.archboard.core.agenda.ScheduleAvailability(settings, directory.getIfAvailable(),
                users.getIfAvailable(), channels.orderedStream().toList(), renderer.getIfAvailable());
    }

    @Bean
    @ConditionalOnMissingBean
    tech.integrall.archboard.core.agenda.ScheduleService archBoardScheduleService(
            ObjectProvider<tech.integrall.archboard.core.agenda.ScheduleStore> store,
            ObjectProvider<tech.integrall.archboard.core.agenda.DeliveryStore> deliveries, DashboardStore dashboards,
            tech.integrall.archboard.core.agenda.ScheduleAvailability availability, PermissionEvaluator permissions,
            TenantSettings settings, AuditSink audit, ObjectProvider<Clock> clock) {
        return new tech.integrall.archboard.core.agenda.ScheduleService(
                store.getIfAvailable(() -> tech.integrall.archboard.core.agenda.ScheduleStore.UNAVAILABLE),
                deliveries.getIfAvailable(() -> tech.integrall.archboard.core.agenda.DeliveryStore.UNAVAILABLE), dashboards,
                availability, permissions, settings, audit, clock.getIfAvailable(Clock::systemUTC));
    }

    /** Execução das ocorrências e das novas tentativas (ADR-031, itens 3, 8 e 9). */
    @Bean
    @ConditionalOnMissingBean
    tech.integrall.archboard.core.agenda.ScheduleRunner archBoardScheduleRunner(
            ObjectProvider<tech.integrall.archboard.core.agenda.ScheduleStore> store,
            ObjectProvider<tech.integrall.archboard.core.agenda.DeliveryStore> deliveries, DashboardStore dashboards,
            DashboardService access, DatasetService datasets, tech.integrall.archboard.core.agenda.ScheduleAvailability availability,
            tech.integrall.archboard.core.agenda.RenderTicketService tickets,
            tech.integrall.archboard.core.agenda.ScheduleService service, TenantSettings settings, AuditSink audit,
            ObjectProvider<Clock> clock) {
        return new tech.integrall.archboard.core.agenda.ScheduleRunner(
                store.getIfAvailable(() -> tech.integrall.archboard.core.agenda.ScheduleStore.UNAVAILABLE),
                deliveries.getIfAvailable(() -> tech.integrall.archboard.core.agenda.DeliveryStore.UNAVAILABLE), dashboards,
                access, datasets, availability, tickets, service, settings, audit, clock.getIfAvailable(Clock::systemUTC));
    }

    /** Verificação periódica ({@code schedule.poll-interval}), só com {@code schedule.available} na instalação. */
    @Bean
    @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "archboard.schedule.available",
            havingValue = "true")
    ScheduleWorker archBoardScheduleWorker(tech.integrall.archboard.core.agenda.ScheduleRunner runner,
                                           InstallationSettings installation, ObjectProvider<Clock> clock) {
        return new ScheduleWorker(runner, installation.get(SettingsCatalog.SCHEDULE_POLL_INTERVAL),
                clock.getIfAvailable(Clock::systemUTC));
    }

    /**
     * Desenho padrão, quando o módulo {@code archboard-render} está no classpath, o hospedeiro não fornece um
     * {@code DashboardRenderer} e a instalação informa {@code render.chromium-path} e {@code render.page-url}.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "tech.integrall.archboard.render.ChromiumRenderer")
    static class DesenhoDoModulo {

        @Bean
        @ConditionalOnMissingBean(tech.integrall.archboard.core.agenda.DashboardRenderer.class)
        @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = {"archboard.render.chromium-path",
                "archboard.render.page-url"})
        tech.integrall.archboard.core.agenda.DashboardRenderer archBoardDashboardRenderer(InstallationSettings installation) {
            return new tech.integrall.archboard.render.ChromiumRenderer(
                    java.nio.file.Path.of(installation.get(SettingsCatalog.RENDER_CHROMIUM_PATH)),
                    installation.get(SettingsCatalog.RENDER_PAGE_URL), installation.get(SettingsCatalog.RENDER_MAX_CONCURRENT));
        }
    }

    /** Tíquetes de desenho (ADR-031, item 6), no mesmo {@code CacheStore} dos dados. */
    @Bean
    @ConditionalOnMissingBean
    tech.integrall.archboard.core.agenda.RenderTicketService archBoardRenderTicketService(CacheStore cache) {
        return new tech.integrall.archboard.core.agenda.RenderTicketService(cache);
    }

    /**
     * Repositório de arquivos (RFC-003, seção 4). {@code assets.store = database} usa a tabela do ArchBoard;
     * {@code custom} exige um {@code AssetStore} do hospedeiro. {@code disk} e {@code s3} ainda não existem e impedem a
     * subida, como o {@code stream.transport}. Sem loja, o recurso fica desligado com {@code asset.store.unavailable}.
     */
    @Bean
    @ConditionalOnMissingBean
    tech.integrall.archboard.core.arquivos.AssetService archBoardAssetService(
            ObjectProvider<tech.integrall.archboard.core.arquivos.AssetStore> store, InstallationSettings installation,
            PermissionEvaluator permissions, TenantSettings settings, AuditSink audit, ObjectProvider<Clock> clock) {
        String tipo = installation.get(SettingsCatalog.ASSETS_STORE);
        if (!"database".equals(tipo) && !"custom".equals(tipo)) {
            throw new IllegalStateException("assets.store.unavailable: só database e custom existem nesta versão (RFC-003, seção 4)");
        }
        tech.integrall.archboard.core.arquivos.AssetStore loja = store.getIfAvailable();
        if (loja == null && "custom".equals(tipo)) {
            throw new IllegalStateException("assets.store.missing: assets.store = custom exige um bean AssetStore do hospedeiro");
        }
        return new tech.integrall.archboard.core.arquivos.AssetService(
                loja != null ? loja : tech.integrall.archboard.core.arquivos.AssetStore.UNAVAILABLE, permissions, settings, audit,
                clock.getIfAvailable(Clock::systemUTC));
    }

    /** Pacotes (RFC-004, seção 5; ADR-028): exportar e analisar. */
    @Bean
    @ConditionalOnMissingBean
    tech.integrall.archboard.core.pacotes.PackageService archBoardPackageService(DashboardStore dashboardStore,
            DashboardService dashboards, DatasetService datasets, ObjectProvider<ConnectionStore> connections,
            ObjectProvider<tech.integrall.archboard.core.arquivos.AssetStore> assets,
            ObjectProvider<tech.integrall.archboard.core.pacotes.PackageImportStore> imports, DashboardFormat format, TenantSettings settings,
            InstallationSettings installation, AuditSink audit, ObjectProvider<Clock> clock) {
        // Sem PackageImportStore (hospedeiro com lojas próprias), a importação responde 501 (ADR-028, item 3).
        return new tech.integrall.archboard.core.pacotes.PackageService(dashboardStore, dashboards, datasets, connections.getIfAvailable(),
                assets.getIfAvailable(() -> tech.integrall.archboard.core.arquivos.AssetStore.UNAVAILABLE), imports.getIfAvailable(), format,
                settings, installation, audit, clock.getIfAvailable(Clock::systemUTC));
    }

    /**
     * Templates (RFC-004, seção 4): os do produto vêm de um {@code TemplateProvider} do hospedeiro ou, sem ele, dos
     * arquivos {@code archboard/templates/*.json} do classpath; os do tenant, da loja (JPA por padrão).
     */
    @Bean
    @ConditionalOnMissingBean
    tech.integrall.archboard.core.templates.TemplateService archBoardTemplateService(
            ObjectProvider<tech.integrall.archboard.core.templates.TemplateStore> store,
            ObjectProvider<tech.integrall.archboard.core.templates.TemplateProvider> product, DashboardService dashboards,
            DatasetService datasets, DashboardFormat format, PermissionEvaluator permissions, TenantSettings settings, AuditSink audit,
            ObjectProvider<Clock> clock, org.springframework.context.ApplicationContext context) {
        tech.integrall.archboard.core.templates.TemplateProvider produto = product.getIfAvailable(
                () -> new ClasspathTemplateProvider(context.getClassLoader(), format));
        return new tech.integrall.archboard.core.templates.TemplateService(
                store.getIfAvailable(() -> tech.integrall.archboard.core.templates.TemplateStore.UNAVAILABLE), produto, dashboards,
                datasets, format, permissions, settings, audit, clock.getIfAvailable(Clock::systemUTC));
    }

    // ---------------------------------------------------------------------------------------------
    // Assistente de IA (ADR-009, ADR-026)

    /**
     * Sessões do assistente. Sem implementação de {@code DesignAssistant} (bean do hospedeiro ou módulo
     * {@code archboard-assistant}) ou sem armazenamento de sessões, o assistente fica indisponível: o botão some e a
     * API responde {@code assistant.unavailable}, sem impedir a subida.
     */
    @Bean
    @ConditionalOnMissingBean
    tech.integrall.archboard.core.assistente.AssistantService archBoardAssistantService(
            ObjectProvider<tech.integrall.archboard.core.assistente.DesignAssistant> assistant,
            ObjectProvider<tech.integrall.archboard.core.assistente.DesignAssistantFactory> factory,
            ObjectProvider<ConnectionStore> connectionStore, ObjectProvider<SecretCipher> cipher,
            ObjectProvider<tech.integrall.archboard.core.dados.saida.OutboundPolicy> outbound,
            ObjectProvider<tech.integrall.archboard.core.assistente.AssistantSessionStore> store, DashboardService dashboards,
            DashboardFormat format, DatasetService datasets, DataService data, TenantSettings settings,
            PermissionEvaluator permissions, AuditSink audit, ObjectProvider<Clock> clock) {
        // O do hospedeiro tem preferência; sem ele, o do módulo archboard-assistant, com a chave da conexão llm do
        // tenant ou a da instalação, escolhida a cada mensagem (ADR-026, adendo, item 3).
        return new tech.integrall.archboard.core.assistente.AssistantService(assistant.getIfUnique(), factory.getIfAvailable(),
                connectionStore.getIfAvailable(), cipher.getIfAvailable(), outbound.getIfAvailable(), store.getIfAvailable(),
                dashboards, format, datasets, data, settings, permissions, audit, clock.getIfAvailable(Clock::systemUTC));
    }

    /** Com o módulo {@code archboard-assistant} no classpath: provedor por API compatível com a da OpenAI (ADR-026). */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "tech.integrall.archboard.assistant.DefaultDesignAssistant")
    static class AssistenteDoModulo {

        @Bean
        @ConditionalOnMissingBean
        tech.integrall.archboard.core.assistente.DesignAssistantFactory archBoardDesignAssistantFactory() {
            return new tech.integrall.archboard.assistant.DefaultDesignAssistantFactory();
        }
    }

    /** Respostas do assistente, fora da thread da requisição: cada uma dura o que o modelo demorar, dentro do orçamento. */
    @Bean(name = "archBoardAssistantExecutor", destroyMethod = "shutdownNow")
    @ConditionalOnMissingBean(name = "archBoardAssistantExecutor")
    java.util.concurrent.ExecutorService archBoardAssistantExecutor() {
        java.util.concurrent.atomic.AtomicInteger n = new java.util.concurrent.atomic.AtomicInteger();
        return java.util.concurrent.Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "archboard-assistant-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
    }

    /** Persistência padrão no PostgreSQL do hospedeiro, no schema do ArchBoard. */
    // ---------------------------------------------------------------------------------------------
    // Tempo real (ADR-011 e adendo; ADR-025)

    /** Agendador dos streams: reconexão das origens, carência, amostragem e batimento do SSE. */
    @Bean(name = "archBoardStreamScheduler", destroyMethod = "shutdownNow")
    @ConditionalOnMissingBean(name = "archBoardStreamScheduler")
    java.util.concurrent.ScheduledExecutorService archBoardStreamScheduler() {
        java.util.concurrent.atomic.AtomicInteger n = new java.util.concurrent.atomic.AtomicInteger();
        return java.util.concurrent.Executors.newScheduledThreadPool(2, r -> {
            Thread t = new Thread(r, "archboard-stream-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
    }

    /** Conector WebSocket, do núcleo. */
    @Bean
    @ConditionalOnMissingBean(tech.integrall.archboard.core.dados.stream.WebSocketConnector.class)
    tech.integrall.archboard.core.dados.stream.WebSocketConnector archBoardWebSocketConnector(
            tech.integrall.archboard.core.dados.saida.OutboundPolicy outbound,
            @org.springframework.beans.factory.annotation.Qualifier("archBoardStreamScheduler")
            java.util.concurrent.ScheduledExecutorService agenda) {
        return new tech.integrall.archboard.core.dados.stream.WebSocketConnector(outbound, agenda);
    }

    /**
     * Ponte de tempo real. Só o transporte SSE existe nesta versão: com {@code stream.transport = websocket}, a
     * aplicação não sobe (ADR-011, adendo, item 5).
     */
    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean
    tech.integrall.archboard.core.dados.stream.StreamHub archBoardStreamHub(
            ObjectProvider<tech.integrall.archboard.core.dados.stream.StreamConnector> connectors, ConnectionStore connectionStore,
            SecretCipher cipher, TenantSettings settings, InstallationSettings installation, ObjectProvider<Clock> clock,
            @org.springframework.beans.factory.annotation.Qualifier("archBoardStreamScheduler")
            java.util.concurrent.ScheduledExecutorService agenda) {
        if (!"sse".equals(installation.get(SettingsCatalog.STREAM_TRANSPORT))) {
            throw new IllegalStateException("stream.transport.unavailable: só o transporte sse existe nesta versão (ADR-011)");
        }
        return new tech.integrall.archboard.core.dados.stream.StreamHub(connectors.orderedStream().toList(), connectionStore,
                cipher, settings, clock.getIfAvailable(Clock::systemUTC), agenda);
    }

    @Bean
    @ConditionalOnMissingBean
    tech.integrall.archboard.core.dados.stream.StreamService archBoardStreamService(DataService data,
            tech.integrall.archboard.core.dados.stream.StreamHub hub, AuditSink audit, ObjectProvider<Clock> clock) {
        return new tech.integrall.archboard.core.dados.stream.StreamService(data, hub, audit, clock.getIfAvailable(Clock::systemUTC));
    }

    /** Conector MQTT, quando o módulo {@code archboard-mqtt} está no classpath (ADR-025, item 2). */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "tech.integrall.archboard.mqtt.MqttConnector")
    static class Mqtt {

        @Bean
        @ConditionalOnMissingBean(tech.integrall.archboard.mqtt.MqttConnector.class)
        tech.integrall.archboard.mqtt.MqttConnector archBoardMqttConnector(
                tech.integrall.archboard.core.dados.saida.OutboundPolicy outbound,
                @org.springframework.beans.factory.annotation.Qualifier("archBoardStreamScheduler")
                java.util.concurrent.ScheduledExecutorService agenda) {
            return new tech.integrall.archboard.mqtt.MqttConnector(outbound, agenda);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnBean(DataSource.class)
    static class JpaDefaults {

        @Bean(destroyMethod = "close")
        @ConditionalOnMissingBean
        ArchBoardPersistence archBoardPersistence(DataSource dataSource, InstallationSettings installation) {
            return new ArchBoardPersistence(dataSource, installation.get(SettingsCatalog.SCHEMA));
        }

        @Bean
        @ConditionalOnMissingBean
        DashboardStore archBoardDashboardStore(ArchBoardPersistence persistence) {
            return new JpaDashboardStore(persistence);
        }

        /** Importação de pacotes numa transação do banco do ArchBoard (ADR-028). */
        @Bean
        @ConditionalOnMissingBean
        tech.integrall.archboard.core.pacotes.PackageImportStore archBoardPackageImportStore(ArchBoardPersistence persistence) {
            return new tech.integrall.archboard.jpa.JpaPackageImportStore(persistence);
        }

        @Bean
        @ConditionalOnMissingBean
        tech.integrall.archboard.core.templates.TemplateStore archBoardTemplateStore(ArchBoardPersistence persistence) {
            return new tech.integrall.archboard.jpa.JpaTemplateStore(persistence);
        }

        /** Só com {@code assets.store = database}; com {@code custom}, a loja é do hospedeiro. */
        @Bean
        @ConditionalOnMissingBean
        @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "archboard.assets.store",
                havingValue = "database", matchIfMissing = true)
        tech.integrall.archboard.core.arquivos.AssetStore archBoardAssetStore(ArchBoardPersistence persistence) {
            return new tech.integrall.archboard.jpa.JpaAssetStore(persistence);
        }

        @Bean
        @ConditionalOnMissingBean
        tech.integrall.archboard.core.painel.exibicao.DisplayLinkStore archBoardDisplayLinkStore(ArchBoardPersistence persistence) {
            return new tech.integrall.archboard.jpa.JpaDisplayLinkStore(persistence);
        }

        @Bean
        @ConditionalOnMissingBean
        tech.integrall.archboard.core.agenda.ScheduleStore archBoardScheduleStore(ArchBoardPersistence persistence) {
            return new tech.integrall.archboard.jpa.JpaScheduleStore(persistence);
        }

        @Bean
        @ConditionalOnMissingBean
        tech.integrall.archboard.core.agenda.DeliveryStore archBoardDeliveryStore(ArchBoardPersistence persistence) {
            return new tech.integrall.archboard.jpa.JpaDeliveryStore(persistence);
        }

        @Bean
        @ConditionalOnMissingBean
        tech.integrall.archboard.core.assistente.AssistantSessionStore archBoardAssistantSessionStore(ArchBoardPersistence persistence) {
            return new tech.integrall.archboard.jpa.JpaAssistantSessionStore(persistence);
        }

        @Bean
        @ConditionalOnMissingBean
        AuditSink archBoardAuditSink(ArchBoardPersistence persistence) {
            return new JpaAuditSink(persistence);
        }

        @Bean
        @ConditionalOnMissingBean
        TenantSettingStore archBoardTenantSettingStore(ArchBoardPersistence persistence) {
            return new JpaTenantSettingStore(persistence);
        }

        @Bean
        @ConditionalOnMissingBean
        DatasetStore archBoardDatasetStore(ArchBoardPersistence persistence) {
            return new JpaDatasetStore(persistence);
        }

        @Bean
        @ConditionalOnMissingBean
        ConnectionStore archBoardConnectionStore(ArchBoardPersistence persistence) {
            return new JpaConnectionStore(persistence);
        }

        /** Pool por conexão cadastrada; o hospedeiro que tem o próprio DataSource fornece outro registro. */
        @Bean(destroyMethod = "close")
        @ConditionalOnMissingBean(ConnectionRegistry.class)
        PooledConnectionRegistry archBoardConnectionRegistry(ConnectionStore store, SecretCipher cipher,
                                                             InstallationSettings installation) {
            return new PooledConnectionRegistry(store, cipher, installation.get(SettingsCatalog.DATA_POOL_MAX_SIZE),
                    installation.get(SettingsCatalog.DATA_POOL_IDLE_TIMEOUT));
        }
    }

    /** API REST, em aplicação web Servlet. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass(name = "org.springframework.web.servlet.DispatcherServlet")
    @Import(ArchBoardRestConfiguration.class)
    static class Rest {
    }
}
