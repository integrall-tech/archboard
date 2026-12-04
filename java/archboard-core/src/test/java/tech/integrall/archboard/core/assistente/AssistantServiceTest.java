package tech.integrall.archboard.core.assistente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditEventTypes;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.DataService;
import tech.integrall.archboard.core.dados.InMemoryDatasetStore;
import tech.integrall.archboard.core.dados.cache.InMemoryCacheStore;
import tech.integrall.archboard.core.dados.catalogo.DatasetService;
import tech.integrall.archboard.core.dados.definicao.DatasetType;
import tech.integrall.archboard.core.dados.definicao.OutputField;
import tech.integrall.archboard.core.dados.definicao.ScopeRule;
import tech.integrall.archboard.core.dados.execucao.DatasetContract;
import tech.integrall.archboard.core.dados.execucao.DatasetProvider;
import tech.integrall.archboard.core.dados.execucao.DatasetQuery;
import tech.integrall.archboard.core.dados.execucao.DatasetResult;
import tech.integrall.archboard.core.dados.execucao.FieldInfo;
import tech.integrall.archboard.core.dados.execucao.ProviderDatasetExecutor;
import tech.integrall.archboard.core.erro.NotFoundException;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.armazenamento.InMemoryDashboardStore;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.permissao.Roles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Sessões do assistente pelo núcleo (add-design-assistant, grupo 2; spec design-assistant). */
class AssistantServiceTest {

    static final JsonMapper JSON = JsonMapper.builder().build();

    final Clock relogio = Clock.fixed(Instant.parse("2026-12-03T12:00:00Z"), ZoneOffset.UTC);
    final RecordingAuditSink auditoria = new RecordingAuditSink();
    final InMemoryTenantSettingStore parametros = new InMemoryTenantSettingStore();
    final RolePermissionEvaluator permissoes = new RolePermissionEvaluator();
    final InMemoryAssistantSessionStore sessoes = new InMemoryAssistantSessionStore();

    /** Metas por supervisor: uma linha, que só pode ir ao modelo com as amostras ligadas. */
    final DatasetProvider metas = new DatasetProvider() {
        @Override
        public String key() {
            return "metas.supervisor";
        }

        @Override
        public DatasetContract contract() {
            return new DatasetContract("Metas", List.of(), List.of(new OutputField("realizado", "number", "measure", "BRL", null),
                    new OutputField("meta", "number", "measure", "BRL", null)), ScopeRule.tenantOnly());
        }

        @Override
        public DatasetResult execute(DatasetQuery query, Scope scope) {
            return new DatasetResult(List.of(new FieldInfo("realizado", "number", "BRL"), new FieldInfo("meta", "number", "BRL")),
                    List.of(Map.of("realizado", 81_000, "meta", 100_000)), false);
        }
    };

    final Scope autor = new Scope("tenant-a", "ana", Set.of(Roles.DASH_AUTHOR), Map.of());
    final Scope outroAutor = new Scope("tenant-a", "bia", Set.of(Roles.DASH_AUTHOR), Map.of());
    final Scope leitor = new Scope("tenant-a", "caio", Set.of(Roles.DASH_VIEWER), Map.of());
    final Scope admin = new Scope("tenant-a", "root", Set.of(Roles.DASH_ADMIN), Map.of());

    TenantSettings configuracao(InstallationSettings instalacao) {
        return new TenantSettings(new DefaultSettingsProvider(parametros, instalacao, relogio), instalacao, permissoes, auditoria,
                relogio, List.of());
    }

    record Ambiente(AssistantService servico, DashboardService paineis, TenantSettings configuracao, String painel) {
    }

    Ambiente ambiente(DesignAssistant assistente, Map<String, String> instalacao) {
        Map<String, String> raw = new HashMap<>(instalacao);
        raw.put("settings.cache-ttl", "0s");
        TenantSettings cfg = configuracao(InstallationSettings.from(raw));
        DatasetService catalogo = new DatasetService(new InMemoryDatasetStore(), List.of(metas), (t, k) -> Optional.empty(),
                permissoes, cfg, auditoria, relogio);
        DashboardService paineis = new DashboardService(new InMemoryDashboardStore(), permissoes, auditoria, new DashboardFormat(),
                cfg, relogio, List.of(catalogo));
        DataService dados = new DataService(paineis, new DashboardFormat(), catalogo,
                Map.of(DatasetType.PROVIDER, new ProviderDatasetExecutor(List.of(metas))), permissoes, cfg,
                new InMemoryCacheStore(relogio), auditoria, relogio);
        String painel = paineis.create(autor, PatchValidatorTest.painel("grid").toString()).id();
        return new Ambiente(new AssistantService(assistente, sessoes, paineis, new DashboardFormat(), catalogo, dados, cfg,
                permissoes, auditoria, relogio), paineis, cfg, painel);
    }

    Ambiente ambiente(DesignAssistant assistente) {
        return ambiente(assistente, Map.of());
    }

    static JsonNode catalogo() {
        return JSON.readTree("""
                [{"type": "kpi-card", "typeVersion": 1, "category": "indicator", "aiDescription": "Um número."},
                 {"type": "gauge", "typeVersion": 1, "category": "indicator", "aiDescription": "Atingimento de meta."}]""");
    }

    /** Propõe o medidor, mostra o rascunho e responde em texto. */
    static final DesignAssistant MEDIDOR = new DesignAssistant() {
        @Override
        public void respond(AssistantRequest request, AssistantTools tools, AssistantEventSink events) {
            events.emit(new AssistantEvent.Text("Encontrei metas.supervisor. "));
            JsonNode r = tools.call(AssistantTools.PROPOSE_PATCH,
                    PatchValidatorTest.patch("[" + PatchValidatorTest.MEDIDOR.formatted(6, 0, "metas.supervisor") + "]"));
            tools.call(AssistantTools.RENDER_DRAFT, JSON.createObjectNode().put("draftId", r.path("draftId").asString()));
            tools.reportTokens(1500);
            events.emit(new AssistantEvent.Text("Proponho um medidor."));
        }

        @Override
        public String promptVersion() {
            return "sha256:abc";
        }
    };

    List<AssistantEvent> enviar(Ambiente a, Scope quem, String sessao, String texto) {
        List<AssistantEvent> eventos = new ArrayList<>();
        a.servico().prepare(quem, sessao, texto, List.of(), null, "pt-BR").run(eventos::add, () -> false);
        return eventos;
    }

    @Test
    void mensagemComRascunhoGravaConversaRascunhoEAuditoria() {
        Ambiente a = ambiente(MEDIDOR);
        AssistantSessionStore.Session s = a.servico().create(autor, a.painel(), catalogo());
        List<AssistantEvent> eventos = enviar(a, autor, s.id(), "Adicione um medidor com o atingimento da meta");

        assertThat(eventos).extracting(AssistantEvent::type)
                .containsExactly("text", "tool", "tool", "tool", "draft", "tool", "text", "done");
        assertThat(eventos.get(eventos.size() - 1)).isEqualTo(new AssistantEvent.Done(1500, 2));
        assertThat(sessoes.messages("tenant-a", s.id())).extracting(AssistantSessionStore.Message::role, AssistantSessionStore.Message::text)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("user", "Adicione um medidor com o atingimento da meta"),
                        org.assertj.core.groups.Tuple.tuple("assistant", "Encontrei metas.supervisor. Proponho um medidor."));
        assertThat(sessoes.drafts("tenant-a", s.id())).singleElement().satisfies(d -> {
            assertThat(d.pending()).isTrue();
            assertThat(d.summary()).isEqualTo("teste");
        });
        assertThat(auditoria.events()).filteredOn(e -> e.type().equals(AuditEventTypes.ASSISTANT_DRAFT_PROPOSED)).singleElement()
                .satisfies(e -> {
                    assertThat(e.resourceType()).isEqualTo("dashboard");
                    assertThat(e.resourceId()).isEqualTo(a.painel());
                    assertThat(e.details()).containsEntry("summary", "teste").containsEntry("promptVersion", "sha256:abc")
                            .containsEntry("operations", 1);
                });
    }

    // Cenário: Consulta de auditoria — o evento traz autor, data, resumo e decisão.
    @Test
    void decisaoAuditadaUmaVezSo() {
        Ambiente a = ambiente(MEDIDOR);
        AssistantSessionStore.Session s = a.servico().create(autor, a.painel(), catalogo());
        enviar(a, autor, s.id(), "Adicione um medidor");
        String rascunho = sessoes.drafts("tenant-a", s.id()).get(0).id();

        assertThat(a.servico().decide(autor, s.id(), rascunho, "accepted").decision()).isEqualTo("accepted");
        AuditEvent decidido = auditoria.events().stream().filter(e -> e.type().equals(AuditEventTypes.ASSISTANT_DRAFT_DECIDED))
                .findFirst().orElseThrow();
        assertThat(decidido.userId()).isEqualTo("ana");
        assertThat(decidido.occurredAt()).isEqualTo(relogio.instant());
        assertThat(decidido.details()).containsEntry("decision", "accepted").containsEntry("summary", "teste");

        assertThatThrownBy(() -> a.servico().decide(autor, s.id(), rascunho, "discarded"))
                .isInstanceOfSatisfying(AssistantException.class, e -> assertThat(e.code()).isEqualTo(AssistantException.DRAFT_DECIDED));
        assertThatThrownBy(() -> a.servico().decide(autor, s.id(), rascunho, "talvez"))
                .isInstanceOfSatisfying(AssistantException.class, e -> assertThat(e.code()).isEqualTo(AssistantException.INVALID));
        assertThatThrownBy(() -> a.servico().decide(outroAutor, s.id(), rascunho, "accepted")).isInstanceOf(NotFoundException.class);
    }

    // Cenário: Chamadas de ferramenta demais — a mensagem termina em erro e o rascunho mostrado fica.
    @Test
    void orcamentoEstouradoTerminaEmErroEORascunhoFica() {
        DesignAssistant insistente = (request, tools, events) -> {
            MEDIDOR.respond(request, tools, events);
            for (int i = 0; i < 20; i++) {
                tools.listWidgetTypes();
            }
        };
        Ambiente a = ambiente(insistente);
        a.configuracao().set(admin, "assistant.max-tool-calls", JSON.getNodeFactory().numberNode(12));
        AssistantSessionStore.Session s = a.servico().create(autor, a.painel(), catalogo());
        List<AssistantEvent> eventos = enviar(a, autor, s.id(), "Adicione um medidor");
        assertThat(eventos.get(eventos.size() - 1)).isEqualTo(new AssistantEvent.Error("assistant.budget.exceeded"));
        assertThat(eventos).noneMatch(e -> e instanceof AssistantEvent.Done);
        assertThat(sessoes.drafts("tenant-a", s.id())).hasSize(1);
    }

    @Test
    void falhaDaImplementacaoTerminaEmErroSemDerrubarOServidor() {
        Ambiente a = ambiente((request, tools, events) -> {
            throw new IllegalStateException("provedor fora do ar");
        });
        AssistantSessionStore.Session s = a.servico().create(autor, a.painel(), catalogo());
        assertThat(enviar(a, autor, s.id(), "Oi")).containsExactly(new AssistantEvent.Error(AssistantService.FAILED));
    }

    @Test
    void historicoVaiNaMensagemSeguinteEAGavetaReabreComARConversa() {
        List<AssistantRequest> pedidos = new ArrayList<>();
        Ambiente a = ambiente((request, tools, events) -> {
            pedidos.add(request);
            events.emit(new AssistantEvent.Text("ok " + pedidos.size()));
        });
        AssistantSessionStore.Session s = a.servico().create(autor, a.painel(), catalogo());
        enviar(a, autor, s.id(), "primeira");
        enviar(a, autor, s.id(), "segunda");
        assertThat(pedidos.get(1).history()).extracting(AssistantRequest.Turn::text).containsExactly("primeira", "ok 1");
        assertThat(pedidos.get(1).locale()).isEqualTo("pt-BR");
        assertThat(pedidos.get(1).model()).isEqualTo("anthropic/claude-haiku-5.5");
        assertThat(a.servico().latest(autor, a.painel())).get().satisfies(v -> {
            assertThat(v.session().id()).isEqualTo(s.id());
            assertThat(v.messages()).hasSize(4);
        });
        assertThat(a.servico().latest(outroAutor, a.painel())).isEmpty();
    }

    @Test
    void ajustarLevaORascunhoEmDiscussaoAoContexto() {
        AtomicReference<JsonNode> contexto = new AtomicReference<>();
        Ambiente a = ambiente((request, tools, events) -> {
            if (request.message().equals("ajuste")) {
                contexto.set(tools.getDashboardContext());
            } else {
                MEDIDOR.respond(request, tools, events);
            }
        });
        AssistantSessionStore.Session s = a.servico().create(autor, a.painel(), catalogo());
        enviar(a, autor, s.id(), "Adicione um medidor");
        String rascunho = sessoes.drafts("tenant-a", s.id()).get(0).id();
        a.servico().prepare(autor, s.id(), "ajuste", List.of("w1"), rascunho, "pt-BR").run(e -> { }, () -> false);
        assertThat(contexto.get().path("draft").path("summary").asString()).isEqualTo("teste");
        assertThat(contexto.get().path("selection").get(0).asString()).isEqualTo("w1");
        assertThatThrownBy(() -> a.servico().prepare(autor, s.id(), "ajuste", List.of(), "r-inexistente", "pt-BR"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void modeloDoTenantSoSeAInstalacaoOferece() {
        AtomicReference<String> modelo = new AtomicReference<>();
        Ambiente a = ambiente((request, tools, events) -> modelo.set(request.model()));
        AssistantSessionStore.Session s = a.servico().create(autor, a.painel(), catalogo());
        a.configuracao().set(admin, "assistant.model", JSON.getNodeFactory().stringNode("google/gemini-2.5-flash-lite"));
        enviar(a, autor, s.id(), "oi");
        assertThat(modelo.get()).isEqualTo("google/gemini-2.5-flash-lite");
        a.configuracao().set(admin, "assistant.model", JSON.getNodeFactory().stringNode("openai/qualquer"));
        enviar(a, autor, s.id(), "oi");
        assertThat(modelo.get()).isEqualTo("anthropic/claude-haiku-5.5");
    }

    // Cenários: Instalação sem chave; Assistente desligado.
    @Test
    void indisponivelDesligadoSemPermissaoECatalogoInvalido() {
        assertThatThrownBy(() -> {
            Ambiente a = ambiente(null);
            a.servico().create(autor, a.painel(), catalogo());
        }).isInstanceOfSatisfying(AssistantException.class, e -> assertThat(e.code()).isEqualTo(AssistantException.UNAVAILABLE));
        Ambiente semNaInstalacao = ambiente(MEDIDOR, Map.of("assistant.available", "false"));
        assertThatThrownBy(() -> semNaInstalacao.servico().create(autor, semNaInstalacao.painel(), catalogo()))
                .isInstanceOfSatisfying(AssistantException.class, e -> assertThat(e.code()).isEqualTo(AssistantException.UNAVAILABLE));
        assertThat(semNaInstalacao.configuracao().effectiveForEditor(autor).get("assistant.enabled").asBoolean()).isFalse();

        Ambiente a = ambiente(MEDIDOR);
        assertThat(a.configuracao().effectiveForEditor(autor).get("assistant.enabled").asBoolean()).isTrue();
        assertThatThrownBy(() -> a.servico().create(leitor, a.painel(), catalogo())).isInstanceOf(PermissionDeniedException.class);
        assertThatThrownBy(() -> a.servico().create(autor, a.painel(), JSON.readTree("[{\"type\": \"x\"}]")))
                .isInstanceOf(WidgetTypeCatalog.InvalidCatalogException.class);
        AssistantSessionStore.Session s = a.servico().create(autor, a.painel(), catalogo());
        assertThatThrownBy(() -> a.servico().prepare(autor, s.id(), " ", List.of(), null, "pt-BR"))
                .isInstanceOfSatisfying(AssistantException.class, e -> assertThat(e.code()).isEqualTo(AssistantException.INVALID));
        a.configuracao().set(admin, "assistant.enabled", JSON.getNodeFactory().booleanNode(false));
        assertThatThrownBy(() -> a.servico().prepare(autor, s.id(), "oi", List.of(), null, "pt-BR"))
                .isInstanceOfSatisfying(AssistantException.class, e -> assertThat(e.code()).isEqualTo(AssistantException.DISABLED));
        assertThat(a.configuracao().effectiveForEditor(autor).get("assistant.enabled").asBoolean()).isFalse();
    }

    // Cenário: Opção desligada; e, ligada, só o que o escopo de quem pede deixa ver, até o limite.
    @Test
    void amostrasSoComOEnvioLigadoEPelaPreviaDeQuemPede() {
        AtomicReference<JsonNode> datasets = new AtomicReference<>();
        Ambiente a = ambiente((request, tools, events) -> datasets.set(tools.listDatasets()));
        AssistantSessionStore.Session s = a.servico().create(autor, a.painel(), catalogo());
        enviar(a, autor, s.id(), "oi");
        assertThat(datasets.get().get(0).has("sample")).isFalse();
        assertThat(datasets.get().toString()).doesNotContain("81000");

        a.configuracao().set(admin, "assistant.send-data-samples", JSON.getNodeFactory().booleanNode(true));
        enviar(a, autor, s.id(), "oi");
        // Autor sem permissão de prévia de dataset: vai sem amostra.
        assertThat(datasets.get().get(0).path("sample")).isEmpty();

        Scope gestor = new Scope("tenant-a", "ana", Set.of(Roles.DASH_AUTHOR, Roles.DATASET_ADMIN), Map.of());
        enviar(a, gestor, s.id(), "oi");
        assertThat(datasets.get().get(0).path("sample")).hasSize(1);
        assertThat(datasets.get().get(0).path("sample").get(0).path("realizado").asInt()).isEqualTo(81_000);
    }

    // ADR-026, adendo: chave da conexão llm do tenant, com prioridade sobre a da instalação.
    @Test
    void conexaoLlmDoTenantTemPrioridadeSobreAChaveDaInstalacao() {
        var cifra = new tech.integrall.archboard.core.seguranca.AesGcmSecretCipher(
                "k1:" + java.util.Base64.getEncoder().encodeToString(new byte[32]));
        var conexoes = new tech.integrall.archboard.core.dados.InMemoryConnectionStore();
        List<String> chamadas = new ArrayList<>();
        List<String> resolvidos = new ArrayList<>();
        AtomicReference<String> modelo = new AtomicReference<>();
        DesignAssistantFactory fabrica = (url, chave) -> {
            chamadas.add(url + "|" + chave);
            return (request, tools, events) -> modelo.set(request.model());
        };
        Map<String, String> raw = new HashMap<>(Map.of("settings.cache-ttl", "0s", "assistant.api-key", "sk-or-instalacao",
                "security.block-private-hosts", "false"));
        TenantSettings cfg = new TenantSettings(new DefaultSettingsProvider(parametros, InstallationSettings.from(raw), relogio),
                InstallationSettings.from(raw), permissoes, auditoria, relogio, List.of(), List.of(new AssistantConnectionValidator(conexoes)));
        var saida = new tech.integrall.archboard.core.dados.saida.OutboundPolicy(cfg, host -> {
            resolvidos.add(host);
            return List.of(java.net.InetAddress.getByAddress(host, new byte[] {104, 18, 2, 3}));
        });
        DatasetService catalogo = new DatasetService(new InMemoryDatasetStore(), List.of(metas), (t, k) -> Optional.empty(),
                permissoes, cfg, auditoria, relogio);
        DashboardService paineis = new DashboardService(new InMemoryDashboardStore(), permissoes, auditoria, new DashboardFormat(),
                cfg, relogio, List.of(catalogo));
        AssistantService servico = new AssistantService(null, fabrica, conexoes, cifra, saida, sessoes, paineis, new DashboardFormat(),
                catalogo, null, cfg, permissoes, auditoria, relogio);
        String painel = paineis.create(autor, PatchValidatorTest.painel("grid").toString()).id();
        AssistantSessionStore.Session s = servico.create(autor, painel, catalogo());

        // Sem conexão: a chave da instalação, na URL da instalação, e o modelo da lista.
        a(servico, s.id());
        assertThat(chamadas).containsExactly("https://openrouter.ai/api/v1|sk-or-instalacao");
        assertThat(modelo.get()).isEqualTo("anthropic/claude-haiku-5.5");

        // Conexão de outro tipo é recusada ao gravar o parâmetro.
        conexoes.save("tenant-a", new tech.integrall.archboard.core.dados.conexao.StoredConnection("erp.api",
                tech.integrall.archboard.core.dados.conexao.ConnectionKind.HTTP, "https://erp.exemplo.com", null, "Authorization",
                cifra.encrypt("tenant-a", "x"), relogio.instant(), "root"));
        assertThatThrownBy(() -> cfg.set(admin, "assistant.connection", JSON.getNodeFactory().stringNode("erp.api")))
                .isInstanceOfSatisfying(tech.integrall.archboard.core.configuracao.SettingException.class,
                        e -> assertThat(e.code()).isEqualTo(AssistantConnectionValidator.INVALID));

        // Com conexão llm do tenant: a chave dela, decifrada, na URL dela; DNS conferido; modelo livre.
        conexoes.save("tenant-a", new tech.integrall.archboard.core.dados.conexao.StoredConnection("ia.openrouter",
                tech.integrall.archboard.core.dados.conexao.ConnectionKind.LLM, "https://openrouter.ai/api/v1", null, null,
                cifra.encrypt("tenant-a", "sk-or-do-tenant"), relogio.instant(), "root"));
        cfg.set(admin, "http.allowed-hosts", JSON.valueToTree(List.of("openrouter.ai")));
        cfg.set(admin, "assistant.connection", JSON.getNodeFactory().stringNode("ia.openrouter"));
        cfg.set(admin, "assistant.model", JSON.getNodeFactory().stringNode("openai/gpt-qualquer"));
        a(servico, s.id());
        assertThat(chamadas.get(1)).isEqualTo("https://openrouter.ai/api/v1|sk-or-do-tenant");
        assertThat(resolvidos).contains("openrouter.ai");
        assertThat(modelo.get()).isEqualTo("openai/gpt-qualquer");
        // A chave não aparece em nenhum evento de auditoria.
        assertThat(auditoria.events().toString()).doesNotContain("sk-or-do-tenant").doesNotContain("sk-or-instalacao");
    }

    private void a(AssistantService servico, String sessao) {
        servico.prepare(autor, sessao, "oi", List.of(), null, "pt-BR").run(e -> { }, () -> false);
    }
}

