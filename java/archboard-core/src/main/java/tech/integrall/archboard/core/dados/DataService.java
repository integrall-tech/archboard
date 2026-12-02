package tech.integrall.archboard.core.dados;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.cache.CacheStore;
import tech.integrall.archboard.core.dados.catalogo.CatalogEntry;
import tech.integrall.archboard.core.dados.catalogo.DatasetOrigin;
import tech.integrall.archboard.core.dados.catalogo.DatasetService;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinition;
import tech.integrall.archboard.core.dados.definicao.DatasetType;
import tech.integrall.archboard.core.dados.definicao.ScopeRule;
import tech.integrall.archboard.core.dados.execucao.CallParams;
import tech.integrall.archboard.core.dados.execucao.DataQueryException;
import tech.integrall.archboard.core.dados.execucao.DatasetExecutor;
import tech.integrall.archboard.core.dados.execucao.DatasetQuery;
import tech.integrall.archboard.core.dados.execucao.DatasetResult;
import tech.integrall.archboard.core.dados.execucao.ScopeBinding;
import tech.integrall.archboard.core.dados.sql.SqlDialect;
import tech.integrall.archboard.core.dados.sql.SqlLexer;
import tech.integrall.archboard.core.erro.ArchBoardException;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.modelo.Dashboard;
import tech.integrall.archboard.core.painel.modelo.Widget;
import tech.integrall.archboard.core.permissao.Action;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.ResourceRef;
import tech.integrall.archboard.core.permissao.ResourceType;

/**
 * A chamada única de dados, {@code POST /data} (RFC-002, seção 4; tarefa 4.6). Passos, nesta ordem:
 * <ol>
 *   <li>o escopo chega resolvido pelo servidor;</li>
 *   <li>o widget existe no painel ou na publicação e usa o dataset pedido;</li>
 *   <li>permissão de ver o painel ou a publicação e de consultar o dataset;</li>
 *   <li>parâmetros validados; nome reservado é recusado;</li>
 *   <li>chave de cache por tenant, dataset, parâmetros e a parte do escopo que o dataset usa;</li>
 *   <li>execução com os limites efetivos, truncada e marcada;</li>
 *   <li>auditoria {@code data.query}, com sucesso ou erro.</li>
 * </ol>
 * Chamadas iguais simultâneas compartilham uma execução.
 */
public final class DataService {

    public static final String AUDIT_TYPE = "data.query";

    private record Cached(DatasetResult result, Instant generatedAt) {
    }

    private final DashboardService dashboards;
    private final DashboardFormat format;
    private final DatasetService catalog;
    private final Map<DatasetType, DatasetExecutor> executors;
    private final PermissionEvaluator permissions;
    private final TenantSettings settings;
    private final CacheStore cache;
    private final AuditSink audit;
    private final Clock clock;
    private final ConcurrentHashMap<String, CompletableFuture<Cached>> inFlight = new ConcurrentHashMap<>();

    public DataService(DashboardService dashboards, DashboardFormat format, DatasetService catalog,
                       Map<DatasetType, DatasetExecutor> executors, PermissionEvaluator permissions,
                       TenantSettings settings, CacheStore cache, AuditSink audit, Clock clock) {
        this.dashboards = Objects.requireNonNull(dashboards, "dashboards");
        this.format = Objects.requireNonNull(format, "format");
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.executors = Map.copyOf(executors);
        this.permissions = Objects.requireNonNull(permissions, "permissions");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.cache = Objects.requireNonNull(cache, "cache");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public DataResponse query(Scope scope, DataRequest request) {
        Instant start = clock.instant();
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("dataset", request.dataset());
        details.put("dashboardId", request.dashboardId() != null ? request.dashboardId() : request.releaseId());
        details.put("widgetId", request.widgetId());
        try {
            DataResponse response = run(scope, request, details, null);
            details.put("rows", response.rows().size());
            details.put("cached", response.meta().cached());
            details.put("truncated", response.meta().truncated());
            details.put("result", "ok");
            return response;
        } catch (ArchBoardException e) {
            details.put("result", e.code());
            throw e;
        } catch (RuntimeException e) {
            details.put("result", "error");
            throw e;
        } finally {
            details.put("durationMs", Duration.between(start, clock.instant()).toMillis());
            audit.record(new AuditEvent(AUDIT_TYPE, scope.tenantId(), scope.userId(), clock.instant(),
                    "dataset", request.dataset(), details));
        }
    }

    /**
     * Chamada de dados de um link de exibição (ADR-024, item 4): a publicação é a do link, o escopo é o fixo
     * dele, e as regras da chamada de dados valem iguais (o widget existe e usa o dataset, parâmetros
     * validados, limites, cache, auditoria). A permissão vem do token, limitada à publicação: não há papel
     * para conferir. Outra publicação, ou um rascunho, é recusado.
     *
     * @param releaseId     publicação do link
     * @param documentJson  documento dessa publicação
     */
    public DataResponse queryForDisplay(Scope scope, String releaseId, String documentJson, DataRequest request) {
        if (request.dashboardId() != null || (request.releaseId() != null && !request.releaseId().equals(releaseId))) {
            throw new tech.integrall.archboard.core.painel.exibicao.DisplayLinkException(
                    tech.integrall.archboard.core.painel.exibicao.DisplayLinkException.OTHER_RELEASE, Map.of());
        }
        DataRequest daPublicacao = new DataRequest(releaseId, null, request.widgetId(), request.dataset(), request.params());
        Instant start = clock.instant();
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("dataset", request.dataset());
        details.put("dashboardId", releaseId);
        details.put("widgetId", request.widgetId());
        details.put("display", true);
        try {
            DataResponse response = run(scope, daPublicacao, details, documentJson);
            details.put("rows", response.rows().size());
            details.put("cached", response.meta().cached());
            details.put("truncated", response.meta().truncated());
            details.put("result", "ok");
            return response;
        } catch (ArchBoardException e) {
            details.put("result", e.code());
            throw e;
        } catch (RuntimeException e) {
            details.put("result", "error");
            throw e;
        } finally {
            details.put("durationMs", Duration.between(start, clock.instant()).toMillis());
            audit.record(new AuditEvent(AUDIT_TYPE, scope.tenantId(), scope.userId(), clock.instant(),
                    "dataset", request.dataset(), details));
        }
    }

    /** Invalida o cache de um dataset no tenant (RFC-002, seção 6). */
    public void invalidate(Scope scope, String dataset) {
        if (!permissions.can(scope, Action.MANAGE_DATASETS, ResourceRef.of(ResourceType.DATASET, dataset))) {
            throw new PermissionDeniedException(Action.MANAGE_DATASETS.name(), ResourceType.DATASET.name());
        }
        cache.invalidatePrefix(prefix(scope.tenantId(), dataset));
    }

    /**
     * @param documentoDoLink documento da publicação de um link de exibição; com ele, a permissão de leitura e
     *                        de consulta vem do token (ADR-024), e não dos papéis
     */
    /** Dataset de um widget, já conferido: o widget existe, usa o dataset, e quem pede pode consultá-lo. */
    private record Resolvido(CatalogEntry entry, DatasetDefinition definition) {
    }

    private DataResponse run(Scope scope, DataRequest request, Map<String, Object> details, String documentoDoLink) {
        Resolvido r = resolve(scope, request, documentoDoLink);
        CatalogEntry entry = r.entry();
        DatasetDefinition def = r.definition();
        // Dataset de tempo real não responde em /data: o widget abre o canal /streams (ADR-011).
        if (def.type() == DatasetType.STREAM) {
            throw new tech.integrall.archboard.core.dados.stream.StreamException(
                    tech.integrall.archboard.core.dados.stream.StreamException.WRONG_TYPE, Map.of("dataset", def.key()));
        }
        return runResolved(scope, request, details, entry, def);
    }

    /**
     * Passos 1 a 3 da chamada de dados (RFC-002, seção 4), comuns à chamada e ao canal de tempo real: o painel ou a
     * publicação, com a permissão de quem os lê; o widget usa o dataset; permissão de consultar.
     */
    private Resolvido resolve(Scope scope, DataRequest request, String documentoDoLink) {
        if (request.dataset() == null || request.widgetId() == null
                || (request.releaseId() == null) == (request.dashboardId() == null)) {
            throw new DataQueryException(DataQueryException.REQUEST_INVALID, Map.of());
        }
        // Passos 2 e 3: o painel ou a publicação, com a permissão de quem os lê.
        String documentJson = documentoDoLink != null ? documentoDoLink
                : request.releaseId() != null
                ? dashboards.release(scope, request.releaseId()).documentJson()
                : dashboards.get(scope, request.dashboardId()).documentJson();
        Dashboard dashboard = format.read(documentJson);
        Widget widget = Optional.ofNullable(dashboard.getWidgets()).orElse(java.util.List.of()).stream()
                .filter(w -> request.widgetId().equals(w.getId())).findFirst()
                .orElseThrow(() -> new DataQueryException(DataQueryException.WIDGET_NOT_FOUND,
                        Map.of("widgetId", request.widgetId())));
        if (widget.getData() == null || !request.dataset().equals(widget.getData().getDataset())) {
            throw new DataQueryException(DataQueryException.DATASET_NOT_REFERENCED,
                    Map.of("dataset", request.dataset(), "widgetId", request.widgetId()));
        }
        if (documentoDoLink == null && !permissions.can(scope, Action.QUERY, ResourceRef.of(ResourceType.DATASET, request.dataset()))) {
            throw new PermissionDeniedException(Action.QUERY.name(), ResourceType.DATASET.name());
        }
        CatalogEntry entry = catalog.resolve(scope.tenantId(), request.dataset())
                .orElseThrow(() -> new DataQueryException(DataQueryException.DATASET_NOT_FOUND,
                        Map.of("dataset", request.dataset())));
        return new Resolvido(entry, entry.definition());
    }

    /**
     * Canal de tempo real de um widget (ADR-011, adendo, item 1): as mesmas conferências da chamada de dados e o
     * escopo do dataset; recusa dataset que não é {@code stream}.
     *
     * @param documentoDoLink documento da publicação de um link de exibição, ou {@code null}
     */
    public StreamTarget resolveStream(Scope scope, DataRequest request, String documentoDoLink) {
        DatasetDefinition def = resolve(scope, request, documentoDoLink).definition();
        if (def.type() != DatasetType.STREAM) {
            throw new tech.integrall.archboard.core.dados.stream.StreamException(
                    tech.integrall.archboard.core.dados.stream.StreamException.WRONG_TYPE, Map.of("dataset", def.key()));
        }
        return new StreamTarget(def, bindScope(scope, def.scope()));
    }

    /** Linhas da prévia de dataset (RFC-002, seção 4.1). */
    public static final int PREVIEW_MAX_ROWS = 20;
    public static final String PREVIEW_AUDIT_TYPE = "data.preview";

    /**
     * Prévia de um dataset gravado para quem gere datasets (RFC-002, seção 4.1): com o escopo de quem pede, sem
     * painel, sem cache e com até {@link #PREVIEW_MAX_ROWS} linhas. Os erros da execução saem com o código deles.
     */
    public DataResponse preview(Scope scope, String datasetKey, tools.jackson.databind.JsonNode params) {
        Instant start = clock.instant();
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("dataset", datasetKey);
        details.put("preview", true);
        try {
            DatasetDefinition def = previewDefinition(scope, datasetKey);
            if (def.type() == DatasetType.STREAM) {
                throw new tech.integrall.archboard.core.dados.stream.StreamException(
                        tech.integrall.archboard.core.dados.stream.StreamException.WRONG_TYPE, Map.of("dataset", def.key()));
            }
            Map<String, Object> callParams = CallParams.validate(params, def.params());
            details.put("params", CallParams.canonical(callParams));
            ScopeBinding binding = bindScope(scope, def.scope());
            int maxRows = Math.min(PREVIEW_MAX_ROWS, settings.get(scope.tenantId(), SettingsCatalog.DATA_MAX_ROWS));
            Duration tenantTimeout = settings.get(scope.tenantId(), SettingsCatalog.DATA_TIMEOUT);
            Duration timeout = def.timeoutSeconds() == null ? tenantTimeout : min(Duration.ofSeconds(def.timeoutSeconds()), tenantTimeout);
            DatasetExecutor executor = executors.get(def.type());
            if (executor == null) {
                throw new DataQueryException(DataQueryException.DATASET_NOT_FOUND, Map.of("dataset", def.key()));
            }
            DatasetResult r = executor.execute(def, new DatasetQuery(def.key(), callParams, maxRows, timeout, null, null), scope, binding)
                    .limitedTo(maxRows);
            details.put("rows", r.rows().size());
            details.put("result", "ok");
            return new DataResponse(r.fields(), r.rows(), new DataResponse.Meta(false, clock.instant(), r.truncated()));
        } catch (ArchBoardException e) {
            details.put("result", e.code());
            throw e;
        } catch (RuntimeException e) {
            details.put("result", "error");
            throw e;
        } finally {
            details.put("durationMs", Duration.between(start, clock.instant()).toMillis());
            audit.record(new AuditEvent(PREVIEW_AUDIT_TYPE, scope.tenantId(), scope.userId(), clock.instant(), "dataset", datasetKey, details));
        }
    }

    /** Prévia de um dataset {@code stream} (RFC-002, seção 4.1): permissão de gerir datasets e o escopo de quem pede. */
    public StreamTarget resolveStreamPreview(Scope scope, String datasetKey) {
        DatasetDefinition def = previewDefinition(scope, datasetKey);
        if (def.type() != DatasetType.STREAM) {
            throw new tech.integrall.archboard.core.dados.stream.StreamException(
                    tech.integrall.archboard.core.dados.stream.StreamException.WRONG_TYPE, Map.of("dataset", def.key()));
        }
        return new StreamTarget(def, bindScope(scope, def.scope()));
    }

    private DatasetDefinition previewDefinition(Scope scope, String datasetKey) {
        if (!permissions.can(scope, Action.MANAGE_DATASETS, ResourceRef.of(ResourceType.DATASET, datasetKey))) {
            throw new PermissionDeniedException(Action.MANAGE_DATASETS.name(), ResourceType.DATASET.name());
        }
        return catalog.resolve(scope.tenantId(), datasetKey)
                .orElseThrow(() -> new DataQueryException(DataQueryException.DATASET_NOT_FOUND, Map.of("dataset", datasetKey)))
                .definition();
    }

    /** Dataset {@code stream} conferido para um espectador, com o escopo que vale para ele. */
    public record StreamTarget(DatasetDefinition definition, ScopeBinding binding) {
    }

    private DataResponse runResolved(Scope scope, DataRequest request, Map<String, Object> details, CatalogEntry entry,
                                     DatasetDefinition def) {
        // Passo 4: parâmetros; reservados recusados.
        Map<String, Object> params = CallParams.validate(request.params(), def.params());
        details.put("params", CallParams.canonical(params));
        ScopeBinding binding = bindScope(scope, def.scope());

        // Passo 5: chave de cache.
        String key = prefix(scope.tenantId(), def.key()) + CallParams.canonical(params) + "\u0000"
                + scopePart(scope, def, entry.origin(), binding);

        // Passo 6: limites efetivos.
        int maxRows = Math.min(def.maxRows() == null ? Integer.MAX_VALUE : def.maxRows(),
                settings.get(scope.tenantId(), SettingsCatalog.DATA_MAX_ROWS));
        Duration tenantTimeout = settings.get(scope.tenantId(), SettingsCatalog.DATA_TIMEOUT);
        Duration timeout = def.timeoutSeconds() == null ? tenantTimeout
                : min(Duration.ofSeconds(def.timeoutSeconds()), tenantTimeout);
        Duration ttl = def.cacheTtlSeconds() != null ? Duration.ofSeconds(def.cacheTtlSeconds())
                : settings.get(scope.tenantId(), SettingsCatalog.DATA_DEFAULT_CACHE_TTL);

        Optional<Object> hit = cache.get(key);
        if (hit.isPresent() && hit.get() instanceof Cached c) {
            return response(c, true);
        }
        DatasetQuery query = new DatasetQuery(def.key(), params, maxRows, timeout,
                request.dashboardId() != null ? request.dashboardId() : request.releaseId(), request.widgetId());
        Cached fresh = shared(key, () -> {
            DatasetExecutor executor = executors.get(def.type());
            if (executor == null) {
                throw new DataQueryException(DataQueryException.DATASET_NOT_FOUND, Map.of("dataset", def.key()));
            }
            Cached c = new Cached(executor.execute(def, query, scope, binding).limitedTo(maxRows), clock.instant());
            cache.put(key, c, ttl);
            return c;
        });
        return response(fresh, false);
    }

    /** Escopo por atributo: sem o atributo, 403, salvo papel de {@code bypassRoles} (RFC-002, seção 2.1). */
    static ScopeBinding bindScope(Scope scope, ScopeRule rule) {
        if (!rule.byAttribute()) {
            return new ScopeBinding(scope.tenantId(), scope.userId(), null, null, false);
        }
        Object value = scope.attributes().get(rule.attribute());
        if (value != null) {
            return new ScopeBinding(scope.tenantId(), scope.userId(), rule.attribute(), value, false);
        }
        boolean bypass = rule.bypassRoles().stream().anyMatch(scope::hasRole);
        if (!bypass) {
            throw new DataQueryException(DataQueryException.SCOPE_ATTRIBUTE_MISSING, Map.of("attribute", rule.attribute()));
        }
        return new ScopeBinding(scope.tenantId(), scope.userId(), rule.attribute(), null, true);
    }

    /** A parte do escopo que muda o resultado, e só ela (RFC-002, seção 6). */
    private static String scopePart(Scope scope, DatasetDefinition def, DatasetOrigin origin, ScopeBinding binding) {
        StringBuilder sb = new StringBuilder();
        if (def.type() == DatasetType.PROVIDER) {
            // O provider recebe o escopo inteiro: a chave também.
            return sb.append("u=").append(scope.userId()).append(";r=").append(new java.util.TreeSet<>(scope.roles()))
                    .append(";a=").append(new java.util.TreeMap<>(scope.attributes())).toString();
        }
        if (def.type() == DatasetType.SQL && SqlLexer.parse(def.sql(), SqlDialect.POSTGRESQL).references("userId")) {
            sb.append("u=").append(scope.userId()).append(';');
        }
        if (binding.attribute() != null) {
            sb.append(binding.bypassed() ? "bypass" : "a=" + binding.attributeValue());
        }
        return sb.toString();
    }

    private Cached shared(String key, java.util.function.Supplier<Cached> work) {
        CompletableFuture<Cached> mine = new CompletableFuture<>();
        CompletableFuture<Cached> running = inFlight.putIfAbsent(key, mine);
        if (running != null) {
            try {
                return running.join();
            } catch (CompletionException e) {
                throw e.getCause() instanceof RuntimeException r ? r : e;
            }
        }
        try {
            Cached c = work.get();
            mine.complete(c);
            return c;
        } catch (RuntimeException e) {
            mine.completeExceptionally(e);
            throw e;
        } finally {
            inFlight.remove(key, mine);
        }
    }

    private static DataResponse response(Cached c, boolean cached) {
        return new DataResponse(c.result().fields(), c.result().rows(),
                new DataResponse.Meta(cached, c.generatedAt(), c.result().truncated()));
    }

    static String prefix(String tenantId, String dataset) {
        return tenantId + "\u0000" + dataset + "\u0000";
    }

    private static Duration min(Duration a, Duration b) {
        return a.compareTo(b) <= 0 ? a : b;
    }
}
