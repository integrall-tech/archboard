package tech.integrall.archboard.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.agenda.RenderException;
import tech.integrall.archboard.core.agenda.RenderRequest;
import tech.integrall.archboard.core.agenda.RenderedFile;
import tech.integrall.archboard.core.agenda.ScheduleFormat;

/**
 * Tarefa 6.1 contra um Chromium de verdade: o do CI ({@code ARCHBOARD_CHROMIUM}) ou um instalado na máquina. No CI,
 * a falta do Chromium é falha, não teste pulado.
 */
class ChromiumRendererTest {

    private static final String PAGINAS = """
            <!doctype html><html><head><meta charset="utf-8"><style>body{margin:0}</style></head><body><script>
            const marcar = (estado, codigo) => {
              if (codigo) document.documentElement.setAttribute('data-archboard-snapshot-error', codigo);
              document.documentElement.setAttribute('data-archboard-snapshot', estado);
            };
            const caso = location.pathname.slice(1);
            if (!location.hash.includes('ticket=tq-123')) { marcar('error', 'sem-tiquete'); }
            else if (caso === 'pronto') {
              setTimeout(() => {
                document.body.innerHTML = '<div style="height:2000px;background:#0a7">painel</div>';
                marcar('ready');
              }, 300);
            } else if (caso === 'erro') { setTimeout(() => marcar('error', 'data.query.failed'), 100); }
            else if (caso === 'idioma') {
              const pedido = new URLSearchParams(location.hash.slice(1)).get('locale');
              const intl = Intl.DateTimeFormat().resolvedOptions().locale;
              if (pedido === 'es' && intl.startsWith('es')) marcar('ready');
              else marcar('error', 'idioma.' + pedido + '.' + intl.toLowerCase());
            }
            </script></body></html>
            """;

    private static HttpServer servidor;
    private static Path chromium;
    private static List<String> argumentos;

    @BeforeAll
    static void subir() throws IOException {
        chromium = localizar().orElse(null);
        if (System.getenv("CI") != null) {
            assertThat(chromium).as("Chromium do CI (ARCHBOARD_CHROMIUM)").isNotNull();
        }
        Assumptions.assumeTrue(chromium != null, "sem Chromium nesta máquina");
        String extra = System.getenv("ARCHBOARD_CHROMIUM_ARGS");
        argumentos = extra == null || extra.isBlank() ? List.of() : Arrays.asList(extra.trim().split("\\s+"));
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", troca -> {
            byte[] corpo = PAGINAS.getBytes(StandardCharsets.UTF_8);
            troca.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.start();
    }

    @AfterAll
    static void descer() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private static Optional<Path> localizar() {
        String env = System.getenv("ARCHBOARD_CHROMIUM");
        if (env != null && !env.isBlank()) {
            return Optional.of(Path.of(env)).filter(Files::isExecutable);
        }
        return Stream.of("/usr/bin/google-chrome", "/usr/bin/chromium", "/usr/bin/chromium-browser",
                        "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
                        "/Applications/Chromium.app/Contents/MacOS/Chromium")
                .map(Path::of).filter(Files::isExecutable).findFirst();
    }

    private static ChromiumRenderer renderizador(String caso, int simultaneos) {
        return new ChromiumRenderer(chromium, "http://127.0.0.1:" + servidor.getAddress().getPort() + "/" + caso, simultaneos,
                argumentos);
    }

    private static RenderRequest pedido(ScheduleFormat formato, Duration prazo) {
        return new RenderRequest("t1", "r1", "tq-123", formato, 1024, prazo);
    }

    // Cenário (viewer): Pronto depois dos dados; imagem da página inteira.
    @Test
    void pngDaPaginaInteiraDepoisDoSinalDePronto() {
        RenderedFile f = renderizador("pronto", 2).render(pedido(ScheduleFormat.PNG, Duration.ofSeconds(30)));
        assertThat(f.contentType()).isEqualTo("image/png");
        assertThat(Arrays.copyOf(f.bytes(), 8)).containsExactly(0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A);
        ByteBuffer ihdr = ByteBuffer.wrap(f.bytes(), 16, 8);
        assertThat(ihdr.getInt()).isEqualTo(1024);
        assertThat(ihdr.getInt()).isGreaterThanOrEqualTo(2000);
    }

    @Test
    void pdf() {
        RenderedFile f = renderizador("pronto", 2).render(pedido(ScheduleFormat.PDF, Duration.ofSeconds(30)));
        assertThat(f.contentType()).isEqualTo("application/pdf");
        assertThat(new String(f.bytes(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }

    // Cenário (viewer): Widget com erro.
    @Test
    void widgetComErroFazODesenhoFalharComOCodigo() {
        assertThatThrownBy(() -> renderizador("erro", 2).render(pedido(ScheduleFormat.PNG, Duration.ofSeconds(30))))
                .isInstanceOfSatisfying(RenderException.class, e -> {
                    assertThat(e.code()).isEqualTo(RenderException.WIDGET_FAILED);
                    assertThat(e.params()).isEqualTo(Map.of("code", "data.query.failed"));
                });
    }

    @Test
    void semSinalDeProntoEsgotaOPrazo() {
        assertThatThrownBy(() -> renderizador("nunca", 1).render(pedido(ScheduleFormat.PNG, Duration.ofSeconds(4))))
                .isInstanceOfSatisfying(RenderException.class, e -> assertThat(e.code()).isEqualTo(RenderException.TIMEOUT));
    }

    // Adendo de 22/12/2026 ao ADR-031: o desenho sai no idioma de quem recebe.
    @Test
    void idiomaNoFragmentoENoNavegador() {
        RenderedFile f = renderizador("idioma", 1).render(new RenderRequest("t1", "r1", "tq-123", ScheduleFormat.PNG, 800,
                Duration.ofSeconds(30), "es"));
        assertThat(f.contentType()).isEqualTo("image/png");
    }

    @Test
    void tiqueteVaiNoFragmento() {
        assertThat(renderizador("pronto", 1).url("a b")).endsWith("/pronto#ticket=a+b");
        assertThat(renderizador("pronto", 1).url("t", "pt-BR")).endsWith("/pronto#ticket=t&locale=pt-BR");
        assertThat(new ChromiumRenderer(Path.of("x"), "https://h/snap#v=1", 1).url("t")).isEqualTo("https://h/snap#v=1&ticket=t");
    }
}
