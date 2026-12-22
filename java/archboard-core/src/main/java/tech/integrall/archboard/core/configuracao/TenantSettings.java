package tech.integrall.archboard.core.configuracao;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditEventTypes;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.permissao.Action;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.ResourceRef;
import tech.integrall.archboard.core.permissao.ResourceType;
import tools.jackson.databind.JsonNode;

/**
 * Porta única de leitura e gravação de parâmetros no núcleo (spec configuration).
 *
 * <p>Por cima de qualquer {@link SettingsProvider}: chave desconhecida é recusada; gravação exige
 * permissão, nível de tenant, valor na faixa e dentro do limite da instalação; leitura fica dentro do
 * limite; cada alteração vai para a auditoria com valor anterior, valor novo e autor, e notifica os
 * interessados.
 */
public final class TenantSettings {

    private final SettingsProvider provider;
    private final InstallationSettings installation;
    private final PermissionEvaluator permissions;
    private final AuditSink audit;
    private final Clock clock;
    private final List<SettingChangeListener> listeners;
    private final List<SettingValidator> validators;

    public TenantSettings(SettingsProvider provider, InstallationSettings installation, PermissionEvaluator permissions,
                          AuditSink audit, Clock clock, List<SettingChangeListener> listeners) {
        this(provider, installation, permissions, audit, clock, listeners, List.of());
    }

    /** @param validators regras conferidas antes de gravar um parâmetro ({@link SettingValidator}) */
    public TenantSettings(SettingsProvider provider, InstallationSettings installation, PermissionEvaluator permissions,
                          AuditSink audit, Clock clock, List<SettingChangeListener> listeners, List<SettingValidator> validators) {
        // Regras do próprio núcleo vêm antes das do hospedeiro e valem sempre.
        List<SettingValidator> todas = new java.util.ArrayList<>();
        todas.add(tech.integrall.archboard.core.painel.IframeOrigins.VALIDATOR);
        todas.add(tech.integrall.archboard.core.agenda.ScheduleSettingsValidator.VALIDATOR);
        todas.addAll(validators);
        this.validators = List.copyOf(todas);
        this.provider = Objects.requireNonNull(provider, "provider");
        this.installation = Objects.requireNonNull(installation, "installation");
        this.permissions = Objects.requireNonNull(permissions, "permissions");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.listeners = List.copyOf(listeners);
    }

    public InstallationSettings installation() {
        return installation;
    }

    /** Valor de uma chave para o tenant. Chave de instalação vale para todos os tenants. */
    @SuppressWarnings("unchecked")
    public <T> T get(String tenantId, SettingKey<T> key) {
        if (key.level() == SettingLevel.INSTALLATION) {
            return installation.get(key);
        }
        return (T) installation.clamp(key, provider.get(tenantId, key));
    }

    /** Valor pela chave em texto, para quem recebe o nome de fora. */
    public Object get(String tenantId, String keyName) {
        return get(tenantId, known(keyName));
    }

    /**
     * Grava um parâmetro do tenant do escopo (RFC-005, seção 6: {@code PUT /settings/{chave}}).
     *
     * @throws SettingException         chave desconhecida, de instalação, valor inválido ou fora do limite
     * @throws PermissionDeniedException escopo sem permissão de alterar parâmetros
     */
    public void set(Scope scope, String keyName, JsonNode value) {
        SettingKey<?> key = known(keyName);
        if (!permissions.can(scope, Action.MANAGE_SETTINGS, ResourceRef.of(ResourceType.SETTINGS, keyName))) {
            throw new PermissionDeniedException(Action.MANAGE_SETTINGS.name(), ResourceType.SETTINGS.name());
        }
        if (key.level() != SettingLevel.TENANT || key.secret()) {
            throw new SettingException(SettingException.NOT_TENANT_LEVEL, Map.of("key", keyName));
        }
        Object parsed = SettingValues.fromJson(key, value);
        installation.checkLimit(key, parsed);
        for (SettingValidator v : validators) {
            v.check(scope.tenantId(), key, parsed);
        }

        Object previous = get(scope.tenantId(), key);
        provider.set(scope.tenantId(), key, parsed, scope);
        var at = clock.instant();

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("key", keyName);
        details.put("previous", SettingValues.display(key, previous));
        details.put("current", SettingValues.display(key, parsed));
        audit.record(new AuditEvent(AuditEventTypes.SETTING_CHANGED, scope.tenantId(), scope.userId(), at,
                "setting", keyName, details));
        SettingChange change = new SettingChange(scope.tenantId(), keyName, previous, parsed, scope.userId(), at);
        listeners.forEach(l -> l.changed(change));
    }

    /**
     * Catálogo de parâmetros de tenant com valor atual e origem, para a tela gerada do catálogo. Chaves de
     * instalação ficam de fora, salvo como limite das chaves de tenant; segredos nunca aparecem.
     */
    public List<SettingView> describe(Scope scope) {
        if (!permissions.can(scope, Action.VIEW, ResourceRef.collection(ResourceType.SETTINGS))) {
            throw new PermissionDeniedException(Action.VIEW.name(), ResourceType.SETTINGS.name());
        }
        List<SettingView> views = new ArrayList<>();
        for (SettingKey<?> key : SettingsCatalog.all()) {
            if (key.level() != SettingLevel.TENANT || key.secret()) {
                continue;
            }
            SettingOrigin origin = provider.stored(scope.tenantId(), key).isPresent() ? SettingOrigin.TENANT
                    : installation.tenantDefault(key).isPresent() ? SettingOrigin.INSTALLATION : SettingOrigin.CATALOG;
            Object limit = installation.limitValue(key).map(v -> SettingValues.display(
                    SettingsCatalog.find(key.limit().installationKey()).orElseThrow(), v)).orElse(null);
            views.add(new SettingView(key.key(), key.group(), key.type(),
                    key.defaultValue() == null ? null : SettingValues.display(key, key.defaultValue()),
                    key.min() == null ? null : SettingValues.display(key, key.min()),
                    List.copyOf(new TreeSet<>(key.allowed())),
                    limit,
                    key.limit() == null ? null : key.limit().installationKey(),
                    key.limit() == null ? null : key.limit().kind(),
                    displayOrNull(key, get(scope.tenantId(), key)),
                    origin));
        }
        return views;
    }

    /** Chaves fora do grupo do editor que o editor também usa (ADR-023 e adendo de 03/12/2026). */
    private static final List<SettingKey<?>> EDITOR_EXTRA = List.of(SettingsCatalog.DATA_MIN_REFRESH,
            SettingsCatalog.EXPORT_IMAGE_ENABLED, SettingsCatalog.PUBLISH_SELF_PUBLISH, SettingsCatalog.PUBLISH_SLOTS,
            SettingsCatalog.BLUEPRINT_ENABLED, SettingsCatalog.BLUEPRINT_NAVIGATE_ROUTES,
            SettingsCatalog.BLUEPRINT_MAX_EXPRESSION_DEPTH, SettingsCatalog.BLUEPRINT_MAX_EXPRESSION_OPS,
            SettingsCatalog.BLUEPRINT_MAX_LIST_SIZE, SettingsCatalog.ASSISTANT_ENABLED);

    /**
     * Valores efetivos que o editor usa (ADR-023, {@code GET /settings/effective}): as chaves de tenant do
     * grupo "Editor e layout" e as de {@link #EDITOR_EXTRA}, no tipo JSON de cada chave, sem faixa, origem nem
     * segredo. Para quem pode
     * editar painéis.
     */
    public Map<String, JsonNode> effectiveForEditor(Scope scope) {
        if (!permissions.can(scope, Action.EDIT, ResourceRef.collection(ResourceType.DASHBOARD))) {
            throw new PermissionDeniedException(Action.EDIT.name(), ResourceType.SETTINGS.name());
        }
        return effective(scope.tenantId(), key -> SettingsCatalog.GROUP_EDITOR.equals(key.group()) || EDITOR_EXTRA.contains(key));
    }

    /**
     * Chaves que o visualizador usa (ADR-023, adendos): exportar como imagem, cache no aparelho e a execução do
     * blueprint (ligado, passos por disparo e limites das expressões).
     */
    private static final List<SettingKey<?>> VIEWER = List.of(SettingsCatalog.EXPORT_IMAGE_ENABLED,
            SettingsCatalog.MOBILE_OFFLINE_CACHE, SettingsCatalog.MOBILE_UNSUPPORTED_WIDGET, SettingsCatalog.BLUEPRINT_ENABLED, SettingsCatalog.BLUEPRINT_MAX_STEPS,
            SettingsCatalog.BLUEPRINT_MAX_EXPRESSION_DEPTH, SettingsCatalog.BLUEPRINT_MAX_EXPRESSION_OPS,
            SettingsCatalog.BLUEPRINT_MAX_LIST_SIZE, SettingsCatalog.WIDGETS_IFRAME_ALLOWED_ORIGINS);

    /**
     * Valores efetivos que o visualizador usa (ADR-023, adendo; {@code GET /settings/viewer}), com as mesmas
     * regras de {@link #effectiveForEditor}. Para quem pode ver painéis.
     */
    public Map<String, JsonNode> effectiveForViewer(Scope scope) {
        // "Quem pode ver painéis" é quem vê publicações: o leitor não vê rascunhos.
        if (!permissions.can(scope, Action.VIEW, ResourceRef.collection(ResourceType.RELEASE))) {
            throw new PermissionDeniedException(Action.VIEW.name(), ResourceType.SETTINGS.name());
        }
        return effective(scope.tenantId(), VIEWER::contains);
    }

    /**
     * Os mesmos valores de {@link #effectiveForViewer} para o telão aberto por link (ADR-024, adendo de
     * 03/12/2026; {@code GET /display/settings}). Sem conferência de permissão: quem chama já validou o token de
     * exibição, e o tenant é o do link.
     */
    public Map<String, JsonNode> effectiveForDisplay(String tenantId) {
        return effective(tenantId, VIEWER::contains);
    }

    private Map<String, JsonNode> effective(String tenantId, java.util.function.Predicate<SettingKey<?>> wanted) {
        Map<String, JsonNode> values = new LinkedHashMap<>();
        for (SettingKey<?> key : SettingsCatalog.all()) {
            if (wanted.test(key) && key.level() == SettingLevel.TENANT && !key.secret()) {
                Object value = get(tenantId, key);
                // O botão do assistente só aparece com o assistente disponível na instalação (ADR-026, item 5).
                if (key == SettingsCatalog.ASSISTANT_ENABLED && !installation.get(SettingsCatalog.ASSISTANT_AVAILABLE)) {
                    value = false;
                }
                // Valor no tipo JSON da chave: número, booleano, lista, mapa ou texto (duração como "5s").
                values.put(key.key(), value == null ? null : SettingValues.toJson(key, value));
            }
        }
        return values;
    }

    private static Object displayOrNull(SettingKey<?> key, Object value) {
        return value == null ? null : SettingValues.display(key, value);
    }

    private static SettingKey<?> known(String keyName) {
        return SettingsCatalog.find(keyName).orElseThrow(() -> SettingException.unknown(keyName));
    }
}
