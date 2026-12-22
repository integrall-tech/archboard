package tech.integrall.archboard.exemplo;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.util.ContentCachingResponseWrapper;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tech.integrall.archboard.core.agenda.Delivery;
import tech.integrall.archboard.core.agenda.DeliveryChannel;
import tech.integrall.archboard.core.agenda.DeliveryResult;
import tech.integrall.archboard.core.agenda.ScheduleRunner;

/**
 * Aceite do add-scheduled-delivery (tarefas 9.1 e 9.2), de ponta a ponta: o exemplo com PostgreSQL, o desenho pelo
 * Chromium de verdade abrindo a página {@code desenho.html} da aplicação web (o {@code DashboardSnapshot}) e o canal
 * que grava em pasta.
 *
 * <p>Precisa do Chromium ({@code ARCHBOARD_CHROMIUM}, ou o Chrome do macOS) e da aplicação web construída
 * ({@code npm run build} em {@code web/archboard-react} e depois em {@code web/archboard-web}). Faltando um deles, o
 * teste falha: no CI, o job do exemplo instala os dois.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@Import(EnvioAgendadoPontaAPontaTest.Configuracao.class)
// O relógio do teste só anda para frente, como o de verdade: o cache de dados é por escopo e pelo relógio.
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class EnvioAgendadoPontaAPontaTest {

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:15-alpine");
    static final int PORTA = portaLivre();
    static final Path PASTA;
    static final Path WEB = Path.of("../../web/archboard-web/dist").toAbsolutePath().normalize();
    static final String FUSO = "America/Manaus";
    static final String API = "http://localhost:" + PORTA + "/api/archboard/v1";

    static {
        POSTGRES.start();
        try {
            PASTA = Files.createTempDirectory("archboard-envios");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
        r.add("server.port", () -> PORTA);
        // desenho.html e os arquivos da aplicação web, mais o /config.json do exemplo.
        r.add("spring.web.resources.static-locations", () -> "classpath:/static/,file:" + WEB + "/");
        r.add("exemplo.envios.pasta", PASTA::toString);
        r.add("archboard.schedule.available", () -> "true");
        r.add("archboard.schedule.poll-interval", () -> "1h");
        r.add("archboard.render.chromium-path", EnvioAgendadoPontaAPontaTest::chromium);
        r.add("archboard.render.page-url", () -> "http://localhost:" + PORTA + "/desenho.html");
        r.add("archboard.tenant-defaults.schedule.enabled", () -> "true");
        r.add("archboard.tenant-defaults.schedule.timezone", () -> FUSO);
        r.add("archboard.tenant-defaults.schedule.open-url", () -> "http://localhost:" + PORTA + "/#/publicacao/{dashboardId}");
        r.add("archboard.tenant-defaults.schedule.max-attempts", () -> "2");
        r.add("archboard.tenant-defaults.schedule.retry-interval", () -> "1m");
    }

    /** Relógio que o teste avança, no lugar do relógio do sistema. */
    static final class Relogio extends Clock {
        volatile Instant agora = Instant.parse("2026-01-01T00:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }

    /** Canal que sempre falha, para o cenário de repetição limitada. */
    static final class CanalQueFalha implements DeliveryChannel {
        final List<Integer> tentativas = Collections.synchronizedList(new ArrayList<>());

        @Override
        public String key() {
            return "falha";
        }

        @Override
        public String name() {
            return "Canal que falha";
        }

        @Override
        public DeliveryResult deliver(Delivery delivery) {
            tentativas.add(delivery.attempt());
            throw new IllegalStateException("caixa de saída fora do ar");
        }
    }

    /** Respostas de /display/data por tíquete: o escopo com que cada desenho leu os dados. */
    static final Map<String, List<String>> RESPOSTAS = new HashMap<>();

    @TestConfiguration
    static class Configuracao {
        @Bean
        Relogio relogio() {
            return new Relogio();
        }

        @Bean
        CanalQueFalha canalQueFalha() {
            return new CanalQueFalha();
        }

        @Bean
        FilterRegistrationBean<Filter> gravaDadosDoDesenho() {
            Filter f = (req, res, chain) -> {
                ContentCachingResponseWrapper w = new ContentCachingResponseWrapper((HttpServletResponse) res);
                chain.doFilter(req, w);
                String auth = String.valueOf(((HttpServletRequest) req).getHeader("Authorization"));
                synchronized (RESPOSTAS) {
                    RESPOSTAS.computeIfAbsent(auth, k -> new ArrayList<>())
                            .add(new String(w.getContentAsByteArray(), StandardCharsets.UTF_8));
                }
                w.copyBodyToResponse();
            };
            FilterRegistrationBean<Filter> b = new FilterRegistrationBean<>(f);
            b.addUrlPatterns("/api/archboard/v1/display/data");
            return b;
        }
    }

    @Autowired
    Relogio relogio;
    @Autowired
    ScheduleRunner runner;
    @Autowired
    CanalQueFalha canalQueFalha;
    @Autowired
    JdbcTemplate jdbc;

    private final HttpClient http = HttpClient.newHttpClient();
    private static boolean pedidosDeHoje;

    /** O painel filtra "este mês" pela data do navegador: pedidos de hoje para a Ana (v1) e o Bruno (v2). */
    @BeforeEach
    void pedidosDeHoje() {
        if (!pedidosDeHoje) {
            jdbc.update("insert into erp.pedido values ('aurora', 'v1', 'mga', 'Bebidas', current_date, 1111), "
                    + "('aurora', 'v2', 'ldb', 'Bebidas', current_date, 2222)");
            pedidosDeHoje = true;
        }
    }

    @Test
    @Order(1)
    void enviaNoHorarioDoFusoADoisGruposCadaUmSoComASuaCarteira() throws Exception {
        LocalDate dia = LocalDate.now(ZoneOffset.UTC).plusDays(1);
        relogio.agora = dia.atTime(9, 0).toInstant(ZoneOffset.UTC);
        String id = criar("{\"dashboardId\": \"" + painel() + "\", \"frequency\": \"daily\", \"time\": \"07:00\", \"format\": \"png\","
                + " \"groups\": [\"carteira-v1\", \"carteira-v2\"], \"channel\": \"pasta\"}");
        try {
            // 07:00 em Manaus (UTC-4) é 11:00 UTC.
            Instant horario = dia.atTime(11, 0).toInstant(ZoneOffset.UTC);
            assertEquals(horario.toString(), JsonPath.read(chamar("GET", "/schedules/" + id, null), "$.nextRunAt"));

            relogio.agora = horario.minusSeconds(60);
            assertEquals(0, runner.runDue());
            assertTrue(historico(id).isEmpty());

            synchronized (RESPOSTAS) {
                RESPOSTAS.clear();
            }
            relogio.agora = horario.plusSeconds(5);
            assertEquals(1, runner.runDue());

            String h = chamar("GET", "/schedules/" + id + "/deliveries", null);
            List<String> status = JsonPath.read(h, "$[*].status");
            List<String> grupos = JsonPath.read(h, "$[*].groupId");
            List<Integer> destinatarios = JsonPath.read(h, "$[*].recipients");
            assertEquals(List.of("sent", "sent"), status, () -> h + "\n" + RESPOSTAS);
            assertEquals(Set.of("carteira-v1", "carteira-v2"), new HashSet<>(grupos));
            assertEquals(List.of(1, 1), destinatarios);
            List<String> ocorrencias = JsonPath.read(h, "$[*].occurrence");
            assertEquals(Set.of(horario.toString()), new HashSet<>(ocorrencias));

            // Cada pessoa recebeu um desenho próprio.
            byte[] ana = unicoPng(PASTA.resolve("aurora/ana"));
            byte[] bruno = unicoPng(PASTA.resolve("aurora/bruno"));
            assertTrue(ana.length > 1000 && bruno.length > 1000);
            assertFalse(java.util.Arrays.equals(ana, bruno));
            assertArrayEquals(new byte[] {(byte) 0x89, 'P', 'N', 'G'}, java.util.Arrays.copyOf(ana, 4));
            assertTrue(Files.readString(PASTA.resolve("aurora/ana").resolve(nomeDoPng(PASTA.resolve("aurora/ana")) + ".link.txt"))
                    .contains("/#/publicacao/"));

            // E cada desenho leu só a própria carteira: um tíquete viu só a Ana, o outro só o Bruno.
            List<Set<String>> vistos = new ArrayList<>();
            synchronized (RESPOSTAS) {
                for (Map.Entry<String, List<String>> e : RESPOSTAS.entrySet()) {
                    assertTrue(e.getKey().startsWith("Render "), e.getKey());
                    Set<String> nomes = new HashSet<>();
                    for (String corpo : e.getValue()) {
                        if (corpo.contains("\"field\":\"vendedor\"")) {
                            nomes.addAll(JsonPath.read(corpo, "$.rows[*].vendedor"));
                        }
                    }
                    vistos.add(nomes);
                }
            }
            assertEquals(2, vistos.size(), vistos.toString());
            assertTrue(vistos.contains(Set.of("Ana Prado")), () -> vistos + "\n" + RESPOSTAS);
            assertTrue(vistos.contains(Set.of("Bruno Tavares")), vistos.toString());
        } finally {
            chamar("DELETE", "/schedules/" + id, null);
        }
    }

    @Test
    @Order(2)
    void falhaFicaNoHistoricoComOCodigoESemRepetirAlemDoLimite() throws Exception {
        LocalDate dia = LocalDate.now(ZoneOffset.UTC).plusDays(3);
        relogio.agora = dia.atTime(9, 0).toInstant(ZoneOffset.UTC);
        String id = criar("{\"dashboardId\": \"" + painel() + "\", \"frequency\": \"daily\", \"time\": \"08:00\", \"format\": \"pdf\","
                + " \"groups\": [\"carteira-v1\"], \"channel\": \"falha\"}");
        try {
            Instant horario = dia.atTime(12, 0).toInstant(ZoneOffset.UTC);
            relogio.agora = horario.plusSeconds(5);
            assertEquals(1, runner.runDue());

            String h = chamar("GET", "/schedules/" + id + "/deliveries", null);
            assertEquals(List.of("failed"), JsonPath.read(h, "$[*].status"), h);
            assertEquals(List.of("schedule.channel.failed"), JsonPath.read(h, "$[*].errorCode"));
            assertEquals(horario.plusSeconds(5).plusSeconds(60).toString(), JsonPath.read(h, "$[0].retryAt"));

            // Antes do intervalo, nada; depois, a segunda e última tentativa.
            relogio.agora = horario.plusSeconds(30);
            assertEquals(0, runner.runRetries());
            relogio.agora = horario.plusSeconds(70);
            assertEquals(1, runner.runRetries());
            relogio.agora = horario.plusSeconds(600);
            assertEquals(0, runner.runRetries());

            h = chamar("GET", "/schedules/" + id + "/deliveries", null);
            List<Integer> tentativas = JsonPath.read(h, "$[*].attempt");
            assertEquals(Set.of(1, 2), new HashSet<>(tentativas), h);
            assertEquals(List.of("failed", "failed"), JsonPath.read(h, "$[*].status"));
            assertEquals(List.of("schedule.channel.failed", "schedule.channel.failed"), JsonPath.read(h, "$[*].errorCode"));
            List<Object> retry = JsonPath.read(h, "$[?(@.attempt == 2)].retryAt");
            assertEquals(Collections.singletonList(null), retry);
            assertEquals(List.of(1, 2), canalQueFalha.tentativas);
        } finally {
            chamar("DELETE", "/schedules/" + id, null);
        }
    }

    private String painel() throws Exception {
        List<String> ids = JsonPath.read(chamar("GET", "/dashboards", null), "$[?(@.name == 'Vendas do mês')].id");
        return ids.get(0);
    }

    private String criar(String corpo) throws Exception {
        return JsonPath.read(chamar("POST", "/schedules", corpo), "$.id");
    }

    private List<Object> historico(String id) throws Exception {
        return JsonPath.read(chamar("GET", "/schedules/" + id + "/deliveries", null), "$[*]");
    }

    private String chamar(String metodo, String caminho, String corpo) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(API + caminho)).header("Authorization", "Bearer aurora-gestor");
        if (corpo != null) {
            b.header("Content-Type", "application/json");
        }
        HttpResponse<String> r = http.send(b.method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(corpo)).build(), HttpResponse.BodyHandlers.ofString());
        assertTrue(r.statusCode() < 300, metodo + " " + caminho + " -> " + r.statusCode() + " " + r.body());
        return r.body();
    }

    private static String nomeDoPng(Path pasta) throws IOException {
        try (Stream<Path> s = Files.list(pasta)) {
            List<String> pngs = s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".png")).toList();
            assertEquals(1, pngs.size(), pngs.toString());
            return pngs.get(0);
        }
    }

    private static byte[] unicoPng(Path pasta) throws IOException {
        return Files.readAllBytes(pasta.resolve(nomeDoPng(pasta)));
    }

    private static String chromium() {
        String env = System.getenv("ARCHBOARD_CHROMIUM");
        if (env != null && !env.isBlank()) {
            return env;
        }
        Path mac = Path.of("/Applications/Google Chrome.app/Contents/MacOS/Google Chrome");
        if (Files.isExecutable(mac)) {
            return mac.toString();
        }
        throw new IllegalStateException("Chromium não encontrado: informe ARCHBOARD_CHROMIUM");
    }

    private static int portaLivre() {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static {
        if (!Files.exists(WEB.resolve("desenho.html"))) {
            throw new IllegalStateException("Aplicação web sem build: rode npm run build em web/archboard-react e em web/archboard-web ("
                    + WEB + ")");
        }
    }
}
