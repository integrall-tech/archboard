package tech.integrall.archboard.core.assistente;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditEventTypes;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.DataService;
import tech.integrall.archboard.core.dados.catalogo.CatalogEntry;
import tech.integrall.archboard.core.dados.catalogo.DatasetService;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinition;
import tech.integrall.archboard.core.erro.ArchBoardException;
import tech.integrall.archboard.core.erro.NotFoundException;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.permissao.Action;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.ResourceRef;
import tech.integrall.archboard.core.permissao.ResourceType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Sessões do assistente (add-design-assistant, grupo 2; RFC-004, seção 2.3). Confere se o assistente existe na
 * instalação e está ligado no tenant, monta as ferramentas de cada mensagem com o catálogo da sessão, o painel e os
 * datasets visíveis, aplica o orçamento, guarda conversa e rascunhos e registra a auditoria.
 *
 * <p>Uma mensagem tem duas fases: {@link #prepare} confere tudo e pode recusar com erro HTTP; {@link Prepared#run}
 * roda o assistente e responde pelos eventos, já dentro do canal SSE.
 */
public final class AssistantService {

    /** Caracteres de uma mensagem do autor. */
    public static final int MAX_MESSAGE = 4000;
    /** Widgets na seleção enviada com a mensagem. */
    public static final int MAX_SELECTION = 200;
    /** Teto de linhas de amostra: o da prévia de dataset, que lê as amostras. */
    public static final int MAX_SAMPLE_ROWS = DataService.PREVIEW_MAX_ROWS;
    /** Erro inesperado da implementação do assistente. */
    public static final String FAILED = "assistant.failed";

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String RESOURCE_SESSION = "assistant.session";
    private static final String RESOURCE_DRAFT = "assistant.draft";
    private static final String RESOURCE_DASHBOARD = "dashboard";

    /** Implementação do hospedeiro: tem preferência sobre a padrão (ADR-026, adendo, item 3). */
    private final DesignAssistant assistant;
    /** Implementação padrão por chave (módulo {@code archboard-assistant}); {@code null} sem o módulo. */
    private final DesignAssistantFactory factory;
    private final tech.integrall.archboard.core.dados.conexao.ConnectionStore connections;
    private final tech.integrall.archboard.core.seguranca.SecretCipher cipher;
    private final tech.integrall.archboard.core.dados.saida.OutboundPolicy outbound;
    private final AssistantSessionStore store;
    private final DashboardService dashboards;
    private final DashboardFormat format;
    private final DatasetService datasets;
    private final DataService data;
    private final TenantSettings settings;
    private final PermissionEvaluator permissions;
    private final AuditSink audit;
    private final Clock clock;
    private final PatchValidator validator;

    /**
     * @param assistant a implementação; {@code null} quando a instalação não tem assistente (ADR-026, item 5)
     * @param store     obrigatório com assistente; sem armazenamento, o assistente fica indisponível
     * @param data      lê as amostras pela prévia de dataset; {@code null} desliga as amostras
     */
    public AssistantService(DesignAssistant assistant, AssistantSessionStore store, DashboardService dashboards,
                            DashboardFormat format, DatasetService datasets, DataService data, TenantSettings settings,
                            PermissionEvaluator permissions, AuditSink audit, Clock clock) {
        this(assistant, null, null, null, null, store, dashboards, format, datasets, data, settings, permissions, audit, clock);
    }

    /**
     * Com a escolha por tenant (ADR-026, adendo): o assistente do hospedeiro; senão, a implementação padrão com a
     * chave da conexão {@code llm} do tenant ({@code assistant.connection}); senão, com {@code assistant.api-key}.
     *
     * @param factory     implementação padrão por chave; {@code null} sem o módulo {@code archboard-assistant}
     * @param connections conexões do tenant, para a conexão {@code llm}
     * @param cipher      decifra a chave da conexão
     * @param outbound    política de saída, conferida a cada mensagem com conexão do tenant
     */
    public AssistantService(DesignAssistant assistant, DesignAssistantFactory factory,
                            tech.integrall.archboard.core.dados.conexao.ConnectionStore connections,
                            tech.integrall.archboard.core.seguranca.SecretCipher cipher,
                            tech.integrall.archboard.core.dados.saida.OutboundPolicy outbound,
                            AssistantSessionStore store, DashboardService dashboards,
                            DashboardFormat format, DatasetService datasets, DataService data, TenantSettings settings,
                            PermissionEvaluator permissions, AuditSink audit, Clock clock) {
        this.assistant = store == null ? null : assistant;
        this.factory = store == null ? null : factory;
        this.connections = connections;
        this.cipher = cipher;
        this.outbound = outbound;
        this.store = store;
        this.dashboards = Objects.requireNonNull(dashboards, "dashboards");
        this.format = Objects.requireNonNull(format, "format");
        this.datasets = Objects.requireNonNull(datasets, "datasets");
        this.data = data;
        this.settings = Objects.requireNonNull(settings, "settings");
        this.permissions = Objects.requireNonNull(permissions, "permissions");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.validator = new PatchValidator(format);
    }

    /**
     * Há assistente para o tenant (ADR-026, item 5, e adendo, item 3): {@code assistant.available} ligado e uma
     * implementação, do hospedeiro ou a padrão com chave (conexão {@code llm} do tenant ou da instalação). Sem ele, o
     * editor não mostra o botão: {@link #applyAvailability} ajusta {@code assistant.enabled} efetivo.
     */
    public boolean available(String tenantId) {
        if (store == null || !settings.installation().get(SettingsCatalog.ASSISTANT_AVAILABLE)) {
            return false;
        }
        if (assistant != null) {
            return true;
        }
        if (factory == null) {
            return false;
        }
        String conn = settings.get(tenantId, SettingsCatalog.ASSISTANT_CONNECTION);
        if (conn != null && !conn.isBlank()) {
            return tenantConnection(tenantId, conn).isPresent();
        }
        String key = settings.installation().get(SettingsCatalog.ASSISTANT_API_KEY);
        return key != null && !key.isBlank();
    }

    /** Ajusta os valores efetivos do editor ({@code /settings/effective}): sem assistente, {@code assistant.enabled} é falso. */
    public void applyAvailability(String tenantId, java.util.Map<String, JsonNode> effective) {
        if (!available(tenantId) && effective.containsKey(SettingsCatalog.ASSISTANT_ENABLED.key())) {
            effective.put(SettingsCatalog.ASSISTANT_ENABLED.key(), JSON.getNodeFactory().booleanNode(false));
        }
    }

    /** A conversa mais recente do usuário no painel, para a gaveta reabrir com o histórico. */
    public record SessionView(AssistantSessionStore.Session session, List<AssistantSessionStore.Message> messages,
                              List<AssistantSessionStore.Draft> drafts) {
    }

    // --------------------------------------------------------------------------------------------- sessão

    /**
     * Cria a conversa de um painel.
     *
     * @param widgetTypes catálogo de tipos de widget do frontend (tarefa 1.5), tratado como dado não confiável
     * @throws WidgetTypeCatalog.InvalidCatalogException catálogo fora da forma ou grande demais
     */
    public AssistantSessionStore.Session create(Scope scope, String dashboardId, JsonNode widgetTypes) {
        requireUsable(scope, dashboardId);
        WidgetTypeCatalog catalog = WidgetTypeCatalog.parse(widgetTypes,
                settings.get(scope.tenantId(), SettingsCatalog.WIDGETS_ENABLED_TYPES));
        AssistantSessionStore.Session session = new AssistantSessionStore.Session(UUID.randomUUID().toString(),
                scope.tenantId(), dashboardId, scope.userId(), clock.instant(), JSON.writeValueAsString(catalog.toJson()));
        return store.insert(scope.tenantId(), session);
    }

    /** A sessão mais recente do usuário no painel, com falas e rascunhos; vazia se não houver. */
    public java.util.Optional<SessionView> latest(Scope scope, String dashboardId) {
        requireUsable(scope, dashboardId);
        return store.latest(scope.tenantId(), dashboardId, scope.userId())
                .map(s -> new SessionView(s, store.messages(scope.tenantId(), s.id()), store.drafts(scope.tenantId(), s.id())));
    }

    /**
     * Confere a mensagem antes do SSE.
     *
     * @param selection    widgets selecionados no designer
     * @param draftId      rascunho em discussão ("ajustar"), ou {@code null}
     * @param locale       idioma do autor
     */
    public Prepared prepare(Scope scope, String sessionId, String text, List<String> selection, String draftId, String locale) {
        AssistantSessionStore.Session session = own(scope, sessionId);
        requireUsable(scope, session.dashboardId());
        if (text == null || text.isBlank() || text.length() > MAX_MESSAGE) {
            throw new AssistantException(AssistantException.INVALID, Map.of("field", "text", "limit", MAX_MESSAGE));
        }
        List<String> sel = selection == null ? List.of() : List.copyOf(selection);
        if (sel.size() > MAX_SELECTION) {
            throw new AssistantException(AssistantException.INVALID, Map.of("field", "selection", "limit", MAX_SELECTION));
        }
        JsonNode currentDraft = null;
        if (draftId != null) {
            currentDraft = store.findDraft(scope.tenantId(), sessionId, draftId)
                    .map(d -> JSON.readTree(d.patchJson()))
                    .orElseThrow(() -> new NotFoundException(RESOURCE_DRAFT, draftId));
        }
        Chosen chosen = choose(scope.tenantId());
        return new Prepared(scope, session, text, sel, currentDraft, locale, chosen);
    }

    /** O assistente desta mensagem e se a chave é do próprio tenant (que então escolhe o modelo livremente). */
    private record Chosen(DesignAssistant assistant, boolean ownConnection) {
    }

    /** Escolhe o assistente da mensagem; com conexão do tenant, decifra a chave e confere a política de saída. */
    private Chosen choose(String tenantId) {
        if (assistant != null) {
            return new Chosen(assistant, false);
        }
        String conn = settings.get(tenantId, SettingsCatalog.ASSISTANT_CONNECTION);
        if (conn != null && !conn.isBlank()) {
            var c = tenantConnection(tenantId, conn)
                    .orElseThrow(() -> new AssistantException(AssistantException.UNAVAILABLE, Map.of()));
            // DNS resolvido de novo antes de cada saída (ADR-025, item 4).
            outbound.check(tenantId, java.net.URI.create(c.url()));
            return new Chosen(factory.create(c.url(), cipher.decrypt(tenantId, c.secret())), true);
        }
        return new Chosen(factory.create(settings.installation().get(SettingsCatalog.ASSISTANT_BASE_URL),
                settings.installation().get(SettingsCatalog.ASSISTANT_API_KEY)), false);
    }

    /** A conexão {@code llm} do tenant, com segredo. */
    private java.util.Optional<tech.integrall.archboard.core.dados.conexao.StoredConnection> tenantConnection(String tenantId, String key) {
        if (connections == null || cipher == null || outbound == null) {
            return java.util.Optional.empty();
        }
        return connections.find(tenantId, key)
                .filter(c -> c.kind() == tech.integrall.archboard.core.dados.conexao.ConnectionKind.LLM && c.secret() != null);
    }

    /** Uma mensagem conferida, pronta para rodar no canal SSE. */
    public final class Prepared {
        private final Scope scope;
        private final AssistantSessionStore.Session session;
        private final String text;
        private final List<String> selection;
        private final JsonNode currentDraft;
        private final String locale;
        private final Chosen chosen;

        private Prepared(Scope scope, AssistantSessionStore.Session session, String text, List<String> selection,
                         JsonNode currentDraft, String locale, Chosen chosen) {
            this.chosen = chosen;
            this.scope = scope;
            this.session = session;
            this.text = text;
            this.selection = selection;
            this.currentDraft = currentDraft;
            this.locale = locale;
        }

        /**
         * Roda o assistente. Termina sempre com um evento {@code done} ou {@code error}, e grava a conversa e os
         * rascunhos validados.
         */
        public void run(AssistantEventSink events, BooleanSupplier cancelled) {
            String tenant = scope.tenantId();
            List<AssistantRequest.Turn> history = store.messages(tenant, session.id()).stream()
                    .map(m -> new AssistantRequest.Turn(m.role(), m.text())).toList();
            store.appendMessage(tenant, new AssistantSessionStore.Message(UUID.randomUUID().toString(), session.id(),
                    AssistantRequest.Turn.USER, text, clock.instant()));
            StringBuilder answer = new StringBuilder();
            AssistantEventSink sink = e -> {
                if (e instanceof AssistantEvent.Text t) {
                    answer.append(t.delta());
                } else if (e instanceof AssistantEvent.Draft d) {
                    // Gravado antes de o designer ver: o autor pode decidir com o agente ainda respondendo, e o
                    // rascunho fica de pé mesmo que a mensagem termine em erro (orçamento, falha).
                    proposed(d);
                }
                events.emit(e);
            };
            AssistantEvent end;
            AssistantToolbox tools = null;
            try {
                tools = toolbox(sink);
                chosen.assistant().respond(new AssistantRequest(session.id(), locale, model(tenant, chosen.ownConnection()), history, text,
                        cancelled), tools, sink);
                end = new AssistantEvent.Done(tools.tokens(), tools.toolCalls());
            } catch (AssistantBudgetExceededException e) {
                end = new AssistantEvent.Error(AssistantBudgetExceededException.CODE);
            } catch (RuntimeException e) {
                end = new AssistantEvent.Error(FAILED);
            }
            if (!answer.isEmpty()) {
                store.appendMessage(tenant, new AssistantSessionStore.Message(UUID.randomUUID().toString(), session.id(),
                        AssistantRequest.Turn.ASSISTANT, answer.toString(), clock.instant()));
            }
            events.emit(end);
        }

        private void proposed(AssistantEvent.Draft d) {
            store.insertDraft(scope.tenantId(), new AssistantSessionStore.Draft(d.draftId(), session.id(), d.summary(),
                    JSON.writeValueAsString(d.patch()), clock.instant(), null, null));
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("sessionId", session.id());
            details.put("draftId", d.draftId());
            details.put("summary", d.summary() == null ? "" : d.summary());
            details.put("operations", d.patch().path("ops").size());
            if (chosen.assistant().promptVersion() != null) {
                details.put("promptVersion", chosen.assistant().promptVersion());
            }
            record(AuditEventTypes.ASSISTANT_DRAFT_PROPOSED, details);
        }

        private AssistantToolbox toolbox(AssistantEventSink sink) {
            String tenant = scope.tenantId();
            ObjectNode dashboard = (ObjectNode) format.toTree(dashboards.document(scope, session.dashboardId()));
            List<DatasetDefinition> visible = datasets.list(scope).stream().map(CatalogEntry::definition).toList();
            AssistantToolbox.Builder b = AssistantToolbox.builder()
                    .widgetTypes(WidgetTypeCatalog.parse(JSON.readTree(session.widgetTypesJson()), List.of("*")))
                    .datasets(visible)
                    .dashboard(dashboard)
                    .selection(selection)
                    .currentDraft(currentDraft)
                    .validator(validator)
                    .budget(new AssistantToolbox.Budget(settings.get(tenant, SettingsCatalog.ASSISTANT_MAX_TOKENS_PER_MESSAGE),
                            settings.get(tenant, SettingsCatalog.ASSISTANT_MAX_TOOL_CALLS)))
                    .events(sink);
            if (data != null && settings.get(tenant, SettingsCatalog.ASSISTANT_SEND_DATA_SAMPLES)) {
                int max = Math.min(settings.get(tenant, SettingsCatalog.ASSISTANT_MAX_SAMPLE_ROWS), MAX_SAMPLE_ROWS);
                b.samples((key, rows) -> samples(key, rows), max);
            }
            return b.build();
        }

        /** Amostra pela prévia, com o escopo do usuário; sem permissão ou sem parâmetro obrigatório, sem amostra. */
        private List<Map<String, Object>> samples(String key, int rows) {
            try {
                List<Map<String, Object>> all = data.preview(scope, key, JSON.createObjectNode()).rows();
                return new ArrayList<>(all.subList(0, Math.min(rows, all.size())));
            } catch (ArchBoardException e) {
                return List.of();
            }
        }

        private void record(String type, Map<String, Object> details) {
            audit.record(new AuditEvent(type, scope.tenantId(), scope.userId(), clock.instant(), RESOURCE_DASHBOARD,
                    session.dashboardId(), details));
        }
    }

    // --------------------------------------------------------------------------------------------- decisão

    /**
     * Registra a decisão do autor sobre um rascunho (RFC-004, seção 2.3).
     *
     * @param decision {@code accepted} ou {@code discarded}
     */
    public AssistantSessionStore.Draft decide(Scope scope, String sessionId, String draftId, String decision) {
        AssistantSessionStore.Session session = own(scope, sessionId);
        if (!AssistantSessionStore.Draft.ACCEPTED.equals(decision) && !AssistantSessionStore.Draft.DISCARDED.equals(decision)) {
            throw new AssistantException(AssistantException.INVALID, Map.of("field", "decision"));
        }
        String tenant = scope.tenantId();
        AssistantSessionStore.Draft current = store.findDraft(tenant, sessionId, draftId)
                .orElseThrow(() -> new NotFoundException(RESOURCE_DRAFT, draftId));
        if (!current.pending()) {
            throw new AssistantException(AssistantException.DRAFT_DECIDED, Map.of("draftId", draftId, "decision", current.decision()));
        }
        AssistantSessionStore.Draft decided = store.decide(tenant, sessionId, draftId, decision, clock.instant())
                .orElseThrow(() -> new AssistantException(AssistantException.DRAFT_DECIDED, Map.of("draftId", draftId)));
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("sessionId", sessionId);
        details.put("draftId", draftId);
        details.put("summary", decided.summary() == null ? "" : decided.summary());
        details.put("decision", decision);
        audit.record(new AuditEvent(AuditEventTypes.ASSISTANT_DRAFT_DECIDED, tenant, scope.userId(), clock.instant(),
                RESOURCE_DASHBOARD, session.dashboardId(), details));
        return decided;
    }

    // ---------------------------------------------------------------------------------------------

    /** Instalação com assistente, tenant com ele ligado e permissão de editar o painel (que precisa existir). */
    private void requireUsable(Scope scope, String dashboardId) {
        if (!available(scope.tenantId())) {
            throw new AssistantException(AssistantException.UNAVAILABLE, Map.of());
        }
        if (!settings.get(scope.tenantId(), SettingsCatalog.ASSISTANT_ENABLED)) {
            throw new AssistantException(AssistantException.DISABLED, Map.of());
        }
        dashboards.get(scope, dashboardId);
        if (!permissions.can(scope, Action.EDIT, ResourceRef.of(ResourceType.DASHBOARD, dashboardId))) {
            throw new PermissionDeniedException(Action.EDIT.name(), ResourceType.DASHBOARD.name());
        }
    }

    /** A sessão é de quem a criou: a de outro usuário responde como inexistente. */
    private AssistantSessionStore.Session own(Scope scope, String sessionId) {
        if (!available(scope.tenantId())) {
            throw new AssistantException(AssistantException.UNAVAILABLE, Map.of());
        }
        return store.find(scope.tenantId(), sessionId)
                .filter(s -> s.userId().equals(scope.userId()))
                .orElseThrow(() -> new NotFoundException(RESOURCE_SESSION, sessionId));
    }

    /**
     * {@code assistant.model} do tenant: com chave própria, qualquer modelo do provedor; com a da instalação, só os
     * de {@code assistant.models}. Sem escolha válida, o padrão da instalação (ADR-026, adendo, item 6).
     */
    private String model(String tenantId, boolean ownConnection) {
        String chosen = settings.get(tenantId, SettingsCatalog.ASSISTANT_MODEL);
        if (ownConnection && chosen != null && !chosen.isBlank()) {
            return chosen;
        }
        List<String> offered = settings.installation().get(SettingsCatalog.ASSISTANT_MODELS);
        return chosen != null && offered.contains(chosen) ? chosen
                : settings.installation().get(SettingsCatalog.ASSISTANT_DEFAULT_MODEL);
    }
}
