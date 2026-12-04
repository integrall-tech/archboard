package tech.integrall.archboard.core.dados.catalogo;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinition;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinitions;
import tech.integrall.archboard.core.dados.definicao.DatasetType;
import tech.integrall.archboard.core.dados.definicao.TenantRule;
import tech.integrall.archboard.core.dados.execucao.ConnectionHandle;
import tech.integrall.archboard.core.dados.execucao.ConnectionRegistry;
import tech.integrall.archboard.core.dados.execucao.DatasetContract;
import tech.integrall.archboard.core.dados.execucao.DatasetProvider;
import tech.integrall.archboard.core.dados.sql.SqlDialect;
import tech.integrall.archboard.core.erro.NotFoundException;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.PublicationRule;
import tech.integrall.archboard.core.painel.Violation;
import tech.integrall.archboard.core.painel.modelo.Dashboard;
import tech.integrall.archboard.core.permissao.Action;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.ResourceRef;
import tech.integrall.archboard.core.permissao.ResourceType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Catálogo de datasets (RFC-002, seções 2, 5 e 5.2; ADR-007): busca, gravação com as regras do tenant e
 * a regra de publicação "dataset sem regra de tenant não publica".
 *
 * <p>Busca por chave: primeiro o tenant, depois a plataforma, depois os {@link DatasetProvider} do
 * hospedeiro. Chave da plataforma ou de provider não pode ser criada no tenant.
 */
public final class DatasetService implements PublicationRule {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final String RESOURCE = "dataset";

    private final DatasetStore store;
    private final Map<String, DatasetProvider> providers;
    private final ConnectionRegistry connections;
    private final PermissionEvaluator permissions;
    private final TenantSettings settings;
    private final AuditSink audit;
    private final Clock clock;
    private final tech.integrall.archboard.core.dados.conexao.ConnectionStore connectionStore;

    public DatasetService(DatasetStore store, List<DatasetProvider> providers, ConnectionRegistry connections,
                          PermissionEvaluator permissions, TenantSettings settings, AuditSink audit, Clock clock) {
        this(store, providers, connections, permissions, settings, audit, clock, null);
    }

    /**
     * @param connectionStore conexões do tenant, para recusar dataset numa conexão que não serve a dataset (a
     *                        {@code llm}, ADR-026, adendo); {@code null} não confere
     */
    public DatasetService(DatasetStore store, List<DatasetProvider> providers, ConnectionRegistry connections,
                          PermissionEvaluator permissions, TenantSettings settings, AuditSink audit, Clock clock,
                          tech.integrall.archboard.core.dados.conexao.ConnectionStore connectionStore) {
        this.connectionStore = connectionStore;
        this.store = Objects.requireNonNull(store, "store");
        this.providers = providers.stream().collect(Collectors.toUnmodifiableMap(DatasetProvider::key, Function.identity()));
        this.connections = Objects.requireNonNull(connections, "connections");
        this.permissions = Objects.requireNonNull(permissions, "permissions");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    // ---------------------------------------------------------------------------------------------
    // Leitura

    /** Dataset pela chave, para execução: tenant, plataforma, provider. */
    public Optional<CatalogEntry> resolve(String tenantId, String key) {
        Optional<String> tenant = store.find(tenantId, key);
        if (tenant.isPresent()) {
            return Optional.of(new CatalogEntry(read(tenant.get(), false), DatasetOrigin.TENANT));
        }
        Optional<String> platform = store.findPlatform(key);
        if (platform.isPresent()) {
            return Optional.of(new CatalogEntry(read(platform.get(), true), DatasetOrigin.PLATFORM));
        }
        DatasetProvider provider = providers.get(key);
        return provider == null ? Optional.empty() : Optional.of(new CatalogEntry(fromProvider(provider), DatasetOrigin.PROVIDER));
    }

    /** Catálogo visível ao tenant: os dele, os da plataforma e os providers (RFC-002, invariante 6). */
    public List<CatalogEntry> list(Scope scope) {
        require(scope, Action.VIEW, ResourceRef.collection(ResourceType.DATASET));
        Map<String, CatalogEntry> byKey = new LinkedHashMap<>();
        store.list(scope.tenantId()).forEach(j -> put(byKey, read(j, false), DatasetOrigin.TENANT));
        store.listPlatform().forEach(j -> put(byKey, read(j, true), DatasetOrigin.PLATFORM));
        providers.values().forEach(p -> put(byKey, fromProvider(p), DatasetOrigin.PROVIDER));
        return List.copyOf(byKey.values());
    }

    public CatalogEntry get(Scope scope, String key) {
        require(scope, Action.VIEW, ResourceRef.of(ResourceType.DATASET, key));
        return resolve(scope.tenantId(), key).orElseThrow(() -> new NotFoundException(RESOURCE, key));
    }

    // ---------------------------------------------------------------------------------------------
    // Gravação

    /**
     * Cria ou altera dataset do tenant do escopo (RFC-002, seção 5.2): com {@code datasets.authoring} em
     * {@code platform}, só {@code PLATFORM_ADMIN}; em {@code tenant-admin}, também {@code DATASET_ADMIN}.
     * O tipo precisa estar em {@code datasets.allowed-types}.
     */
    public DatasetDefinition save(Scope scope, JsonNode document) {
        DatasetDefinition def = prepare(scope, document);
        boolean existed = store.find(scope.tenantId(), def.key()).isPresent();
        store.save(scope.tenantId(), def.key(), def.document().toString(), scope.userId(), clock.instant());
        record(scope, existed ? "dataset.updated" : "dataset.created", def.key(), Map.of("type", def.type().value()));
        return def;
    }

    /**
     * Confere permissão, conexão, tipo e chave de um dataset do tenant, sem gravar (base de {@link #save} e da importação
     * de pacotes, ADR-028).
     */
    public DatasetDefinition prepare(Scope scope, JsonNode document) {
        if (!canAuthor(scope)) {
            throw new PermissionDeniedException(Action.MANAGE_DATASETS.name(), ResourceType.DATASET.name());
        }
        if (connectionStore != null && document != null && document.path("connection").isString()) {
            String key = document.path("connection").asString();
            connectionStore.find(scope.tenantId(), key).filter(c -> !c.kind().forDatasets()).ifPresent(c -> {
                throw new DatasetCatalogException(DatasetCatalogException.CONNECTION_KIND,
                        Map.of("connection", key, "kind", c.kind().value()));
            });
        }
        DatasetDefinition def = DatasetDefinitions.parse(document, false, dialectFor(scope.tenantId(), document));
        List<String> types = settings.get(scope.tenantId(), SettingsCatalog.DATASETS_ALLOWED_TYPES);
        if (!types.contains(def.type().value())) {
            throw new DatasetCatalogException(DatasetCatalogException.TYPE_NOT_ALLOWED,
                    Map.of("type", def.type().value(), "allowed", types));
        }
        if (store.findPlatform(def.key()).isPresent() || providers.containsKey(def.key())) {
            throw new DatasetCatalogException(DatasetCatalogException.KEY_TAKEN, Map.of("key", def.key()));
        }
        return def;
    }

    /** Quem pode criar e alterar datasets do tenant ({@code datasets.authoring} e o papel). */
    public boolean canAuthor(Scope scope) {
        String authoring = settings.get(scope.tenantId(), SettingsCatalog.DATASETS_AUTHORING);
        boolean platformAdmin = permissions.can(scope, Action.MANAGE_PLATFORM, ResourceRef.collection(ResourceType.PLATFORM));
        return platformAdmin || ("tenant-admin".equals(authoring)
                && permissions.can(scope, Action.MANAGE_DATASETS, ResourceRef.collection(ResourceType.DATASET)));
    }

    /** Cria ou altera dataset da plataforma, que vale para todos os tenants. Só {@code PLATFORM_ADMIN}. */
    public DatasetDefinition savePlatform(Scope scope, JsonNode document) {
        require(scope, Action.MANAGE_PLATFORM, ResourceRef.collection(ResourceType.PLATFORM));
        DatasetDefinition def = DatasetDefinitions.parse(document, true, SqlDialect.POSTGRESQL);
        if (providers.containsKey(def.key())) {
            throw new DatasetCatalogException(DatasetCatalogException.KEY_TAKEN, Map.of("key", def.key()));
        }
        boolean existed = store.findPlatform(def.key()).isPresent();
        store.savePlatform(def.key(), def.document().toString(), scope.userId(), clock.instant());
        record(scope, existed ? "dataset.platform.updated" : "dataset.platform.created", def.key(),
                Map.of("type", def.type().value()));
        return def;
    }

    public void delete(Scope scope, String key) {
        require(scope, Action.MANAGE_DATASETS, ResourceRef.of(ResourceType.DATASET, key));
        if (!store.delete(scope.tenantId(), key)) {
            throw new NotFoundException(RESOURCE, key);
        }
        record(scope, "dataset.deleted", key, Map.of());
    }

    // ---------------------------------------------------------------------------------------------
    // Publicação

    /**
     * Dataset inexistente ou sem regra de tenant impede publicar o painel; a violação nomeia o dataset
     * (spec data-access, "Regra de tenant obrigatória").
     */
    @Override
    public List<Violation> check(Scope scope, Dashboard dashboard, List<String> datasets) {
        List<Violation> violations = new ArrayList<>();
        for (String key : datasets) {
            Optional<CatalogEntry> entry = resolve(scope.tenantId(), key);
            if (entry.isEmpty()) {
                violations.add(Violation.of("$.widgets", "dashboard.dataset.unknown", "dataset", key));
            } else if (entry.get().definition().scope().tenant() == TenantRule.NONE) {
                violations.add(Violation.of("$.widgets", "dashboard.dataset.no-tenant-rule", "dataset", key));
            }
        }
        return violations;
    }

    // ---------------------------------------------------------------------------------------------

    private SqlDialect dialectFor(String tenantId, JsonNode document) {
        if (!document.path("type").asString("").equals(DatasetType.SQL.value()) || !document.path("connection").isString()) {
            return null;
        }
        String connection = document.path("connection").asString();
        return connections.find(tenantId, connection).map(ConnectionHandle::dialect)
                .orElseThrow(() -> new DatasetCatalogException(DatasetCatalogException.CONNECTION_UNKNOWN,
                        Map.of("connection", connection)));
    }

    private static DatasetDefinition read(String json, boolean platform) {
        return DatasetDefinitions.parse(MAPPER.readTree(json), platform, SqlDialect.POSTGRESQL);
    }

    static DatasetDefinition fromProvider(DatasetProvider provider) {
        DatasetContract c = provider.contract();
        ObjectNode doc = MAPPER.createObjectNode();
        doc.put("key", provider.key());
        doc.put("name", c.name());
        doc.put("type", DatasetType.PROVIDER.value());
        doc.putObject("definition").put("provider", provider.key());
        return new DatasetDefinition(provider.key(), c.name(), DatasetType.PROVIDER, null, c.scope(), c.params(),
                doc.get("definition"), c.output(), null, null, null, doc);
    }

    private static void put(Map<String, CatalogEntry> byKey, DatasetDefinition def, DatasetOrigin origin) {
        byKey.putIfAbsent(def.key(), new CatalogEntry(def, origin));
    }

    private void require(Scope scope, Action action, ResourceRef resource) {
        if (!permissions.can(scope, action, resource)) {
            throw new PermissionDeniedException(action.name(), resource.type().name());
        }
    }

    private void record(Scope scope, String type, String key, Map<String, Object> details) {
        audit.record(new AuditEvent(type, scope.tenantId(), scope.userId(), clock.instant(), RESOURCE, key, details));
    }
}
