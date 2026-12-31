package tech.integrall.archboard.core.agenda;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditEventTypes;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.InMemoryDatasetStore;
import tech.integrall.archboard.core.dados.cache.InMemoryCacheStore;
import tech.integrall.archboard.core.dados.catalogo.DatasetService;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;
import tech.integrall.archboard.core.painel.armazenamento.DashboardRelease;
import tech.integrall.archboard.core.painel.armazenamento.InMemoryDashboardStore;
import tech.integrall.archboard.core.painel.armazenamento.ReleaseTarget;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.permissao.Roles;

/**
 * Tarefas 2.4 a 2.7: spec scheduled-delivery, "Destinatários por grupo com o escopo de cada um", "Uma execução por
 * ocorrência", "Repetição limitada" e "Histórico sem conteúdo"; critérios de aceite do pedido ArchBoard-001.
 */
class ScheduleRunnerTest {

    private static final Instant AGORA = Instant.parse("2026-12-22T09:00:00Z");
    private static final Scope PUBLICADOR = new Scope("t1", "pia", Set.of(Roles.DASH_PUBLISHER), Map.of());

    private final RenderTicketServiceTest.MutableClock relogio = new RenderTicketServiceTest.MutableClock(AGORA);
    private final InMemoryScheduleStore agendas = new InMemoryScheduleStore();
    private final InMemoryDeliveryStore historico = new InMemoryDeliveryStore();
    private final InMemoryDashboardStore paineis = new InMemoryDashboardStore();
    private final RecordingAuditSink auditoria = new RecordingAuditSink();
    private final RenderTicketService tiquetes = new RenderTicketService(new InMemoryCacheStore(relogio));

    private final Map<String, List<String>> membros = new HashMap<>(Map.of(
            "rev-a", List.of("a1", "a2", "fantasma", "sem-acesso"),
            "rev-b", List.of("b1")));
    private final Map<String, Scope> escopos = Map.of(
            "a1", new Scope("t1", "a1", Set.of(Roles.DASH_VIEWER), Map.of("revenda", "A")),
            "a2", new Scope("t1", "a2", Set.of(Roles.DASH_VIEWER), Map.of("revenda", "A")),
            "b1", new Scope("t1", "b1", Set.of(Roles.DASH_VIEWER), Map.of("revenda", "B")),
            "sem-acesso", new Scope("t1", "sem-acesso", Set.of(), Map.of("revenda", "A")));

    /** O que cada desenho recebeu pelo tíquete, enquanto o tíquete valia. */
    private final List<RenderTicket> desenhos = new ArrayList<>();
    private final List<String> tiquetesUsados = new ArrayList<>();
    private RuntimeException falhaDoDesenho;
    private final List<Delivery> entregas = new ArrayList<>();
    private DeliveryResult resultadoDoCanal;
    /** Destinatários com quem o canal falha. */
    private final Set<String> falhamNoCanal = new java.util.HashSet<>();

    /** Idioma de cada usuário no diretório; ausente, o diretório não informa. */
    private final Map<String, String> idiomas = new HashMap<>();
    private final List<String> idiomasDosDesenhos = new ArrayList<>();

    private final RecipientDirectory diretorio = new RecipientDirectory() {
        @Override
        public List<RecipientGroup> groups(String tenantId) {
            return List.of(new RecipientGroup("rev-a", "Revenda A"), new RecipientGroup("rev-b", "Revenda B"));
        }

        @Override
        public List<String> members(String tenantId, String groupId) {
            return membros.getOrDefault(groupId, List.of());
        }

        @Override
        public Optional<String> locale(String tenantId, String userId) {
            if ("quebra".equals(idiomas.get(userId))) {
                throw new IllegalStateException("diretório fora do ar");
            }
            return Optional.ofNullable(idiomas.get(userId));
        }
    };
    private final DeliveryChannel email = new DeliveryChannel() {
        @Override
        public String key() {
            return "email";
        }

        @Override
        public String name() {
            return "E-mail";
        }

        @Override
        public DeliveryResult deliver(Delivery d) {
            entregas.add(d);
            if (d.recipients().stream().anyMatch(falhamNoCanal::contains)) {
                return DeliveryResult.failed("canal.fora");
            }
            return resultadoDoCanal != null ? resultadoDoCanal : DeliveryResult.sent(d.recipients().size());
        }
    };
    private final DashboardRenderer desenhista = r -> {
        tiquetesUsados.add(r.ticket());
        idiomasDosDesenhos.add(r.locale());
        desenhos.add(tiquetes.resolve(r.ticket()).orElseThrow());
        if (falhaDoDesenho != null) {
            throw falhaDoDesenho;
        }
        return new RenderedFile(new byte[] {1, 2, 3}, r.format().contentType());
    };

    private ScheduleService servico;
    private ScheduleRunner executor;

    private void montar(Map<String, String> extra, List<String> datasetsDaPublicacao) {
        Map<String, String> inst = new HashMap<>(Map.of("schedule.available", "true",
                "tenant-defaults.schedule.enabled", "true",
                "tenant-defaults.schedule.open-url", "https://erp.exemplo/paineis/{dashboardId}?r={releaseId}"));
        inst.putAll(extra);
        InstallationSettings i = InstallationSettings.from(inst);
        RolePermissionEvaluator permissoes = new RolePermissionEvaluator();
        TenantSettings cfg = new TenantSettings(new DefaultSettingsProvider(new InMemoryTenantSettingStore(), i, relogio), i,
                permissoes, auditoria, relogio, List.of());
        ScheduleAvailability disp = new ScheduleAvailability(cfg, diretorio, (t, u) -> Optional.ofNullable(escopos.get(u)),
                List.of(email), desenhista);
        DatasetService catalogo = new DatasetService(new InMemoryDatasetStore(), List.of(), (t, k) -> Optional.empty(),
                permissoes, cfg, auditoria, relogio);
        DashboardService acesso = new DashboardService(paineis, permissoes, auditoria, new DashboardFormat(), cfg, relogio);
        servico = new ScheduleService(agendas, historico, paineis, disp, permissoes, cfg, auditoria, relogio);
        executor = new ScheduleRunner(agendas, historico, paineis, acesso, catalogo, disp, tiquetes, servico, cfg, auditoria,
                relogio);
        paineis.insert("t1", new DashboardDraft("d1", "Devoluções do mês", "{}", AGORA, "pia", AGORA, "pia", null));
        DashboardRelease r = paineis.addRelease("t1", new DashboardRelease(null, "d1", 0, "{}", datasetsDaPublicacao,
                List.of(new ReleaseTarget(null, Roles.DASH_VIEWER, null)), AGORA, "pia"));
        paineis.activateRelease("t1", "d1", r.id());
    }

    private Schedule agendaDiaria(List<String> grupos) {
        return servico.create(PUBLICADOR, "d1", new ScheduleInput("daily", null, null, "07:00", "pdf", grupos, "email"));
    }

    private void chegarNaOcorrencia(Schedule s) {
        relogio.agora = s.nextRunAt().plusSeconds(5);
    }

    // Critério de aceite: dois grupos de revendas, cada um só com a sua revenda; horário no fuso do tenant.
    @Test
    void doisGruposCadaUmComOProprioEscopo() {
        montar(Map.of(), List.of());
        Schedule s = agendaDiaria(List.of("rev-a", "rev-b"));
        assertThat(s.nextRunAt()).isEqualTo(Instant.parse("2026-12-22T10:00:00Z"));
        assertThat(executor.runDue()).isZero();
        chegarNaOcorrencia(s);
        assertThat(executor.runDue()).isEqualTo(1);

        assertThat(desenhos).extracting(t -> t.scope().attributes().get("revenda")).containsExactly("A", "B");
        assertThat(entregas).hasSize(2);
        assertThat(entregas.get(0).recipients()).containsExactly("a1", "a2");
        assertThat(entregas.get(1).recipients()).containsExactly("b1");
        Delivery d = entregas.get(0);
        assertThat(d.title()).isEqualTo("Devoluções do mês");
        assertThat(d.fileName()).isEqualTo("devolucoes-do-mes-2026-12-22.pdf");
        assertThat(d.link()).startsWith("https://erp.exemplo/paineis/d1?r=");
        assertThat(d.file().contentType()).isEqualTo("application/pdf");
        // Os tíquetes não valem mais depois do desenho.
        assertThat(tiquetesUsados).allSatisfy(t -> assertThat(tiquetes.resolve(t)).isEmpty());

        List<DeliveryRecord> linhas = historico.list("t1", s.id(), 10);
        assertThat(linhas).extracting(DeliveryRecord::status).containsOnly(DeliveryStatus.SENT);
        assertThat(linhas).extracting(DeliveryRecord::groupId).containsExactlyInAnyOrder("rev-a", "rev-b");
        assertThat(linhas).extracting(DeliveryRecord::releaseNumber).containsOnly(1);
        assertThat(agendas.find("t1", s.id()).orElseThrow().nextRunAt()).isEqualTo(Instant.parse("2026-12-23T10:00:00Z"));
        AuditEvent e = auditoria.events().get(auditoria.events().size() - 1);
        assertThat(e.type()).isEqualTo(AuditEventTypes.SCHEDULE_DELIVERY);
        assertThat(e.details()).doesNotContainKeys("recipients-list", "scope", "file");
    }

    // Cenário: Escopo calculado pelo servidor quando um dataset pode filtrar pelo usuário.
    @Test
    void desenhoPorPessoaQuandoUmDatasetPodeFiltrarPeloUsuario() {
        montar(Map.of(), List.of("nao-catalogado"));
        Schedule s = agendaDiaria(List.of("rev-a"));
        chegarNaOcorrencia(s);
        executor.runDue();
        assertThat(desenhos).extracting(t -> t.scope().userId()).containsExactly("a1", "a2");
        assertThat(entregas).extracting(Delivery::recipients).containsExactly(List.of("a1"), List.of("a2"));
    }

    // Cenário: Duas instâncias na mesma ocorrência.
    @Test
    void umaExecucaoPorOcorrencia() {
        montar(Map.of(), List.of());
        Schedule s = agendaDiaria(List.of("rev-b"));
        chegarNaOcorrencia(s);
        assertThat(agendas.advance("t1", s.id(), s.nextRunAt(), s.nextRunAt().plusSeconds(86_400))).isTrue();
        assertThat(executor.runDue()).isZero();
        assertThat(entregas).isEmpty();
    }

    // Cenário: Instalação parada.
    @Test
    void depoisDeUmaParadaSoAMaisRecenteSai() {
        montar(Map.of(), List.of());
        Schedule s = agendaDiaria(List.of("rev-b"));
        relogio.agora = s.nextRunAt().plusSeconds(2 * 86_400 + 60);
        assertThat(executor.runDue()).isEqualTo(1);
        assertThat(entregas).hasSize(1);
        assertThat(entregas.get(0).occurrence()).isEqualTo(s.nextRunAt().plusSeconds(2 * 86_400));
        assertThat(historico.all()).filteredOn(r -> r.status() == DeliveryStatus.SKIPPED)
                .extracting(DeliveryRecord::errorCode).containsExactly(ScheduleRunner.MISSED, ScheduleRunner.MISSED);
    }

    // Critério de aceite: a falha fica no histórico com o motivo e não se repete além do limite.
    @Test
    void falhaRepeteSoODesenhoQueFalhouAteOLimite() {
        montar(Map.of("tenant-defaults.schedule.max-attempts", "2", "tenant-defaults.schedule.retry-interval", "10m"),
                List.of());
        Schedule s = agendaDiaria(List.of("rev-a", "rev-b"));
        chegarNaOcorrencia(s);
        resultadoDoCanal = DeliveryResult.failed("smtp.recusado");
        executor.runDue();
        assertThat(historico.all()).extracting(DeliveryRecord::status).containsOnly(DeliveryStatus.FAILED);
        assertThat(historico.all()).extracting(DeliveryRecord::errorCode).containsOnly("smtp.recusado");
        assertThat(historico.all()).allSatisfy(r -> assertThat(r.retryAt()).isNotNull());

        // Antes da espera, nada; depois, só o desenho da revenda B se recupera.
        assertThat(executor.runRetries()).isZero();
        relogio.agora = relogio.agora.plusSeconds(601);
        entregas.clear();
        resultadoDoCanal = null;
        membros.put("rev-a", List.of());
        assertThat(executor.runRetries()).isEqualTo(2);
        assertThat(historico.all()).filteredOn(r -> r.attempt() == 2).extracting(DeliveryRecord::status)
                .containsExactlyInAnyOrder(DeliveryStatus.SKIPPED, DeliveryStatus.SENT);
        assertThat(entregas).extracting(Delivery::recipients).containsExactly(List.of("b1"));

        // Na última tentativa permitida, a falha não agenda outra.
        membros.put("rev-a", List.of("a1"));
        Schedule s2 = agendaDiaria(List.of("rev-a"));
        relogio.agora = s2.nextRunAt().plusSeconds(5);
        historico.purge(Instant.MAX);
        falhaDoDesenho = new RenderException(RenderException.TIMEOUT, Map.of());
        executor.runDue();
        relogio.agora = relogio.agora.plusSeconds(601);
        executor.runRetries();
        relogio.agora = relogio.agora.plusSeconds(601);
        assertThat(executor.runRetries()).isZero();
        assertThat(historico.list("t1", s2.id(), 10)).extracting(DeliveryRecord::attempt, DeliveryRecord::errorCode)
                .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple(1, RenderException.TIMEOUT),
                        org.assertj.core.groups.Tuple.tuple(2, RenderException.TIMEOUT));
        assertThat(historico.all()).allSatisfy(r -> assertThat(r.retryAt()).isNull());
    }

    @Test
    void entregaParcialNaoSeRepete() {
        montar(Map.of(), List.of());
        Schedule s = agendaDiaria(List.of("rev-a"));
        chegarNaOcorrencia(s);
        resultadoDoCanal = new DeliveryResult(1, "smtp.parcial");
        executor.runDue();
        assertThat(historico.all()).singleElement().satisfies(r -> {
            assertThat(r.status()).isEqualTo(DeliveryStatus.PARTIAL);
            assertThat(r.retryAt()).isNull();
        });
    }

    // Cenário: Painel sem publicação; e limite de destinatários.
    @Test
    void semPublicacaoOuComDestinatariosDemaisNadaSai() {
        montar(Map.of("tenant-defaults.schedule.max-recipients", "2"), List.of());
        Schedule s = agendaDiaria(List.of("rev-a"));
        chegarNaOcorrencia(s);
        executor.runDue();
        assertThat(historico.all()).singleElement().satisfies(r -> {
            assertThat(r.status()).isEqualTo(DeliveryStatus.FAILED);
            assertThat(r.errorCode()).isEqualTo(ScheduleRunner.TOO_MANY_RECIPIENTS);
        });

        historico.purge(Instant.MAX);
        paineis.insert("t1", new DashboardDraft("d2", "Rascunho", "{}", AGORA, "pia", AGORA, "pia", null));
        Schedule rascunho = servico.create(PUBLICADOR, "d2", new ScheduleInput("daily", null, null, "07:00", "png",
                List.of("rev-b"), "email"));
        relogio.agora = rascunho.nextRunAt().plusSeconds(5);
        executor.runDue();
        assertThat(historico.list("t1", rascunho.id(), 10)).extracting(DeliveryRecord::errorCode)
                .contains(ScheduleRunner.NO_RELEASE);
        assertThat(entregas).isEmpty();
    }

    // Cenário: Agenda pausada.
    @Test
    void pausadaNaoSaiNemRegistra() {
        montar(Map.of(), List.of());
        Schedule s = agendaDiaria(List.of("rev-b"));
        servico.pause(PUBLICADOR, s.id());
        chegarNaOcorrencia(s);
        assertThat(executor.runDue()).isZero();
        assertThat(historico.all()).isEmpty();
    }

    @Test
    void historicoAntigoEApagado() {
        montar(Map.of("schedule.history-days", "30"), List.of());
        Schedule s = agendaDiaria(List.of("rev-b"));
        chegarNaOcorrencia(s);
        executor.runDue();
        relogio.agora = relogio.agora.plusSeconds(31L * 86_400);
        assertThat(executor.purgeHistory()).isEqualTo(1);
        assertThat(historico.all()).isEmpty();
    }

    // Adendo de 22/12/2026 ao ADR-031: idioma de quem recebe e código de detalhe.

    @Test
    void escolheOIdiomaPeloCodigoInteiroDepoisPelaLinguaSenaoOPadrao() {
        List<String> locales = List.of("pt-BR", "en-US", "es");
        assertThat(ScheduleRunner.chooseLocale("en-US", locales, "pt-BR")).isEqualTo("en-US");
        assertThat(ScheduleRunner.chooseLocale("EN_us", locales, "pt-BR")).isEqualTo("en-US");
        assertThat(ScheduleRunner.chooseLocale("es-AR", locales, "pt-BR")).isEqualTo("es");
        assertThat(ScheduleRunner.chooseLocale("pt", locales, "en-US")).isEqualTo("pt-BR");
        assertThat(ScheduleRunner.chooseLocale("fr-FR", locales, "pt-BR")).isEqualTo("pt-BR");
        assertThat(ScheduleRunner.chooseLocale(null, locales, "pt-BR")).isEqualTo("pt-BR");
        assertThat(ScheduleRunner.chooseLocale(" ", locales, "pt-BR")).isEqualTo("pt-BR");
    }

    @Test
    void mesmoEscopoComIdiomasDiferentesGeraUmDesenhoPorIdioma() {
        montar(Map.of(), List.of());
        idiomas.put("a1", "pt-BR");
        idiomas.put("a2", "es-AR");
        Schedule s = agendaDiaria(List.of("rev-a"));
        chegarNaOcorrencia(s);
        executor.runDue();

        assertThat(idiomasDosDesenhos).containsExactlyInAnyOrder("pt-BR", "es");
        assertThat(entregas).hasSize(2);
        for (Delivery d : entregas) {
            assertThat(d.recipients()).hasSize(1);
            String quem = d.recipients().get(0);
            assertThat(d.locales()).containsExactly(Map.entry(quem, "a1".equals(quem) ? "pt-BR" : "es"));
        }
        assertThat(historico.list("t1", s.id(), 10)).extracting(DeliveryRecord::renderKey).doesNotHaveDuplicates();
    }

    @Test
    void semIdiomaOuComDiretorioQueFalhaValeOPadraoDaInstalacao() {
        montar(Map.of("default-locale", "en-US"), List.of());
        idiomas.put("a2", "quebra");
        Schedule s = agendaDiaria(List.of("rev-a"));
        chegarNaOcorrencia(s);
        executor.runDue();

        // a1 sem idioma e a2 com o diretório falhando: mesmo escopo e mesmo idioma, um desenho só.
        assertThat(idiomasDosDesenhos).containsExactly("en-US");
        assertThat(entregas).singleElement().satisfies(d -> {
            assertThat(d.recipients()).containsExactlyInAnyOrder("a1", "a2");
            assertThat(d.locales()).containsOnly(Map.entry("a1", "en-US"), Map.entry("a2", "en-US"));
        });
    }

    @Test
    void novaTentativaRefazOMesmoDesenhoNoMesmoIdioma() {
        montar(Map.of(), List.of());
        idiomas.put("a1", "es");
        Schedule s = agendaDiaria(List.of("rev-a"));
        chegarNaOcorrencia(s);
        falhamNoCanal.add("a1");
        executor.runDue();
        falhamNoCanal.clear();
        idiomasDosDesenhos.clear();
        relogio.agora = relogio.agora.plusSeconds(11 * 60);
        executor.runRetries();

        // Só o desenho em espanhol (a1) falhou e é refeito; o de a2 (português) já tinha saído.
        assertThat(idiomasDosDesenhos).containsExactly("es");
    }

    @Test
    void codigoDaPaginaVaiParaOHistoricoComoDetalhe() {
        montar(Map.of(), List.of());
        falhaDoDesenho = new RenderException(RenderException.WIDGET_FAILED, Map.of(RenderException.DETAIL_PARAM, "widget.needs-config"));
        Schedule s = agendaDiaria(List.of("rev-b"));
        chegarNaOcorrencia(s);
        executor.runDue();

        assertThat(historico.list("t1", s.id(), 10)).singleElement().satisfies(r -> {
            assertThat(r.errorCode()).isEqualTo(RenderException.WIDGET_FAILED);
            assertThat(r.detailCode()).isEqualTo("widget.needs-config");
        });
        assertThat(auditoria.events()).filteredOn(e -> AuditEventTypes.SCHEDULE_DELIVERY.equals(e.type()))
                .extracting(e -> e.details().get("detailCode")).containsExactly("widget.needs-config");
    }

    @Test
    void codigoForaDoFormatoNaoVaiParaOHistorico() {
        assertThat(ScheduleRunner.detailCode("data.timeout")).isEqualTo("data.timeout");
        assertThat(ScheduleRunner.detailCode("dataset.stream.wrong-type")).isEqualTo("dataset.stream.wrong-type");
        assertThat(ScheduleRunner.detailCode("<script>alert(1)</script>")).isNull();
        assertThat(ScheduleRunner.detailCode("Widget.Erro")).isNull();
        assertThat(ScheduleRunner.detailCode("semponto")).isNull();
        assertThat(ScheduleRunner.detailCode("a." + "b".repeat(100))).isNull();
        assertThat(ScheduleRunner.detailCode(42)).isNull();
        assertThat(ScheduleRunner.detailCode(null)).isNull();

        montar(Map.of(), List.of());
        falhaDoDesenho = new RenderException(RenderException.WIDGET_FAILED, Map.of(RenderException.DETAIL_PARAM, "Erro qualquer"));
        Schedule s = agendaDiaria(List.of("rev-b"));
        chegarNaOcorrencia(s);
        executor.runDue();
        assertThat(historico.list("t1", s.id(), 10)).singleElement().satisfies(r -> {
            assertThat(r.errorCode()).isEqualTo(RenderException.WIDGET_FAILED);
            assertThat(r.detailCode()).isNull();
        });
    }
}
