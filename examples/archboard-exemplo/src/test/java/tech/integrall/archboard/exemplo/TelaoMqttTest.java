package tech.integrall.archboard.exemplo;

import static org.assertj.core.api.Assertions.assertThat;

import com.hivemq.client.mqtt.MqttClient;
import com.hivemq.client.mqtt.mqtt3.Mqtt3BlockingClient;
import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Saída verificável do add-http-and-stream-datasets: o telão com o contador "Pedidos hoje" atualizado por MQTT,
 * sem endereço nem credencial do broker no tráfego do navegador. E o spike 3.9: 200 espectadores no mesmo canal
 * SSE, com Jetty (ADR-030), PostgreSQL e HiveMQ CE de verdade.
 *
 * <p>Os 200 espectadores conectam no mesmo instante. O Jetty usa a fila de aceitação padrão da JVM e recusa parte da
 * rajada com "connection reset"; o espectador tenta de novo, como o widget do navegador, que reconecta sozinho.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TelaoMqttTest {

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:15-alpine");
    static final GenericContainer<?> BROKER = new GenericContainer<>("hivemq/hivemq-ce:2025.5").withExposedPorts(1883)
            .waitingFor(Wait.forLogMessage(".*Started HiveMQ.*", 1).withStartupTimeout(Duration.ofMinutes(2)));

    static {
        POSTGRES.start();
        BROKER.start();
    }

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
        r.add("exemplo.mqtt.url", () -> "tcp://" + BROKER.getHost() + ":" + BROKER.getMappedPort(1883));
        // O broker do teste está na máquina local: endereço privado, liberado só aqui.
        r.add("archboard.security.block-private-hosts", () -> "false");
    }

    @LocalServerPort
    int porta;

    private final HttpClient http = HttpClient.newHttpClient();
    private static final String API = "/api/archboard/v1";

    private String publicacaoDoTelao(String token) throws Exception {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + porta + API + "/releases?slot="
                + CargaInicial.SLOT_TELAO)).header("Authorization", "Bearer " + token).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(r.statusCode()).isEqualTo(200);
        return JsonPath.read(r.body(), "$.id");
    }

    /** Espectador SSE: guarda as linhas {@code data:} dos eventos de dados, com o instante de chegada. */
    static final class Espectador {
        final List<String> dados = new CopyOnWriteArrayList<>();
        final List<Long> chegadas = new CopyOnWriteArrayList<>();
        final StringBuilder tudo = new StringBuilder();
        final CountDownLatch aberto = new CountDownLatch(1);
        volatile CompletableFuture<?> conexao;
        volatile int reconexoes;
    }

    private static final int TENTATIVAS = 50;

    private Espectador abrir(String token, String release) {
        Espectador e = new Espectador();
        HttpRequest req = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + API + "/streams/pedidos.ao-vivo?releaseId="
                + release + "&widgetId=pedidos-hoje")).header("Authorization", "Bearer " + token)
                .header("Accept", "text/event-stream").build();
        conectar(e, req, 0);
        return e;
    }

    /** Conecta; recusa na conexão (fila de aceitação cheia) é repetida após 100 ms, como o widget faz. */
    private void conectar(Espectador e, HttpRequest req, int tentativa) {
        e.conexao = http.sendAsync(req, HttpResponse.BodyHandlers.ofLines()).handle((r, erro) -> {
            if (erro != null) {
                if (erro.getCause() instanceof java.net.ConnectException && tentativa < TENTATIVAS) {
                    e.reconexoes++;
                    CompletableFuture.delayedExecutor(100, TimeUnit.MILLISECONDS).execute(() -> conectar(e, req, tentativa + 1));
                }
                return null;
            }
            ler(e, r);
            return null;
        });
    }

    private static void ler(Espectador e, HttpResponse<Stream<String>> r) {
        try (Stream<String> linhas = r.body()) {
            String[] evento = {""};
            linhas.forEach(l -> {
                synchronized (e.tudo) {
                    e.tudo.append(l).append('\n');
                }
                if (l.startsWith("event:")) {
                    evento[0] = l.substring(6).trim();
                    if (evento[0].equals("status")) {
                        e.aberto.countDown();
                    }
                } else if (l.startsWith("data:") && evento[0].equals("data")) {
                    e.chegadas.add(System.nanoTime());
                    e.dados.add(l.substring(5));
                }
            });
        }
    }

    private static void publicar(Mqtt3BlockingClient c, String json) {
        c.publishWith().topic("archboard/exemplo/pedidos").payload(json.getBytes(StandardCharsets.UTF_8)).send();
    }

    private static Mqtt3BlockingClient publicador() {
        Mqtt3BlockingClient c = MqttClient.builder().useMqttVersion3().serverHost(BROKER.getHost())
                .serverPort(BROKER.getMappedPort(1883)).buildBlocking();
        c.connect();
        return c;
    }

    // Cenário: Telão com MQTT — só o canal do servidor, nada do broker no tráfego, e só o próprio tenant.
    @Test
    void contadorPedidosHojePorMqtt() throws Exception {
        Espectador aurora = abrir("aurora-gestor", publicacaoDoTelao("aurora-gestor"));
        assertThat(aurora.aberto.await(30, TimeUnit.SECONDS)).isTrue();
        Mqtt3BlockingClient pub = publicador();
        // O conector se conecta ao broker em paralelo: repete até chegar.
        for (int i = 0; i < 50 && aurora.dados.isEmpty(); i++) {
            publicar(pub, "{\"tenant\": \"boreal\", \"total\": 999, \"ts\": 1}");
            publicar(pub, "{\"tenant\": \"aurora\", \"total\": 3415, \"ts\": 1}");
            Thread.sleep(200);
        }
        pub.disconnect();
        assertThat(aurora.dados).isNotEmpty().allSatisfy(d -> assertThat(d).contains("\"pedidos\":3415").doesNotContain("999"));
        String trafego;
        synchronized (aurora.tudo) {
            trafego = aurora.tudo.toString();
        }
        assertThat(trafego).doesNotContain(BROKER.getHost() + ":" + BROKER.getMappedPort(1883)).doesNotContain("archboard/exemplo/pedidos");
        aurora.conexao.cancel(true);
    }

    // Spike 3.9: 200 espectadores; uma assinatura no broker; latência de entrega de cada mensagem a cada espectador.
    @Test
    void duzentosEspectadores() throws Exception {
        String release = publicacaoDoTelao("aurora-gestor");
        long t0 = System.nanoTime();
        List<Espectador> telas = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            telas.add(abrir("aurora-gestor", release));
        }
        for (Espectador e : telas) {
            assertThat(e.aberto.await(60, TimeUnit.SECONDS)).isTrue();
        }
        long abertura = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0);
        Mqtt3BlockingClient pub = publicador();
        // Aquecimento: espera a assinatura com o broker entregar a primeira mensagem a todos.
        for (int i = 0; i < 50 && telas.stream().anyMatch(e -> e.dados.isEmpty()); i++) {
            publicar(pub, "{\"tenant\": \"aurora\", \"total\": 0, \"ts\": 0}");
            Thread.sleep(200);
        }
        telas.forEach(e -> {
            e.dados.clear();
            e.chegadas.clear();
        });
        int mensagens = 20;
        List<Long> enviadas = new ArrayList<>();
        for (int i = 1; i <= mensagens; i++) {
            long agora = System.nanoTime();
            enviadas.add(agora);
            publicar(pub, "{\"tenant\": \"aurora\", \"total\": " + i + ", \"ts\": " + agora + "}");
            Thread.sleep(150);
        }
        Thread.sleep(2000);
        pub.disconnect();

        List<Long> latencias = new ArrayList<>();
        int recebidas = 0;
        for (Espectador e : telas) {
            for (int k = 0; k < e.dados.size(); k++) {
                String d = e.dados.get(k);
                long ts = Long.parseLong(d.replaceAll(".*\"hora\":(\\d+).*", "$1"));
                latencias.add(TimeUnit.NANOSECONDS.toMillis(e.chegadas.get(k) - ts));
                recebidas++;
            }
        }
        Collections.sort(latencias);
        long p50 = latencias.get(latencias.size() / 2);
        long p95 = latencias.get((int) (latencias.size() * 0.95));
        long max = latencias.get(latencias.size() - 1);
        Runtime rt = Runtime.getRuntime();
        System.out.printf("SPIKE-SSE espectadores=200 mensagens=%d entregas=%d/%d abertura=%dms reconexoes=%d p50=%dms p95=%dms max=%dms heap=%dMB threads=%d%n",
                mensagens, recebidas, 200 * mensagens, abertura, telas.stream().mapToInt(e -> e.reconexoes).sum(), p50, p95, max,
                (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024), Thread.activeCount());
        // Todas as mensagens a todos, dentro do limite de 10/s do tenant, sem amostragem.
        assertThat(recebidas).isEqualTo(200 * mensagens);
        assertThat(p95).isLessThan(1000);
        telas.forEach(e -> e.conexao.cancel(true));
    }
}
