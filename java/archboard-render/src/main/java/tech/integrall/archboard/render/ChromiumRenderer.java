package tech.integrall.archboard.render;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import tech.integrall.archboard.core.agenda.DashboardRenderer;
import tech.integrall.archboard.core.agenda.RenderException;
import tech.integrall.archboard.core.agenda.RenderRequest;
import tech.integrall.archboard.core.agenda.RenderedFile;
import tech.integrall.archboard.core.agenda.ScheduleFormat;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * {@link DashboardRenderer} padrão (ADR-031, item 4): abre o Chromium da instalação sem tela, carrega a página de
 * desenho do hospedeiro ({@code render.page-url}) com o tíquete no fragmento, espera o sinal de pronto do
 * {@code DashboardSnapshot} e devolve a imagem da página inteira ou o PDF.
 *
 * <p>Sinal de pronto: o atributo {@value #READY_ATTRIBUTE} do elemento raiz vale {@code ready} ou {@code error}; no
 * erro, {@value #ERROR_ATTRIBUTE} traz o código, e o desenho falha com {@code render.widget-failed}.
 *
 * <p>Cada desenho usa um processo do Chromium com perfil temporário, apagado ao fim; até {@code render.max-concurrent}
 * desenhos ao mesmo tempo. Nada do tíquete vai para log ou mensagem de erro.
 */
public final class ChromiumRenderer implements DashboardRenderer {

    /** Atributo do elemento raiz com {@code ready} ou {@code error}. */
    public static final String READY_ATTRIBUTE = "data-archboard-snapshot";
    /** Atributo do elemento raiz com o código do erro, quando {@value #READY_ATTRIBUTE} vale {@code error}. */
    public static final String ERROR_ATTRIBUTE = "data-archboard-snapshot-error";

    private static final Pattern DEVTOOLS = Pattern.compile("DevTools listening on (ws://\\S+)");
    private static final int INITIAL_HEIGHT = 800;
    private static final long POLL_MILLIS = 200;
    private static final String PROBE = "[document.documentElement.getAttribute('" + READY_ATTRIBUTE + "'),"
            + " document.documentElement.getAttribute('" + ERROR_ATTRIBUTE + "')]";

    private final Path chromium;
    private final String pageUrl;
    private final Semaphore slots;
    private final List<String> extraArgs;
    private final HttpClient http = HttpClient.newHttpClient();

    /**
     * @param chromium      executável do Chromium ({@code render.chromium-path})
     * @param pageUrl       página de desenho do hospedeiro ({@code render.page-url})
     * @param maxConcurrent desenhos ao mesmo tempo ({@code render.max-concurrent})
     */
    public ChromiumRenderer(Path chromium, String pageUrl, int maxConcurrent) {
        this(chromium, pageUrl, maxConcurrent, List.of());
    }

    /**
     * @param extraArgs argumentos a mais para o Chromium, para o hospedeiro que monta o próprio bean (por exemplo, o
     *                  {@code --no-sandbox} de um contêiner sem espaço de nomes de usuário)
     */
    public ChromiumRenderer(Path chromium, String pageUrl, int maxConcurrent, List<String> extraArgs) {
        this.chromium = Objects.requireNonNull(chromium, "chromium");
        this.pageUrl = Objects.requireNonNull(pageUrl, "pageUrl");
        if (maxConcurrent < 1) {
            throw new IllegalArgumentException("maxConcurrent < 1");
        }
        this.slots = new Semaphore(maxConcurrent, true);
        this.extraArgs = List.copyOf(extraArgs);
    }

    @Override
    public RenderedFile render(RenderRequest request) {
        Instant deadline = Instant.now().plus(request.timeout());
        boolean acquired;
        try {
            acquired = slots.tryAcquire(Math.max(0, Duration.between(Instant.now(), deadline).toMillis()), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RenderException(RenderException.FAILED, Map.of());
        }
        if (!acquired) {
            throw new RenderException(RenderException.TIMEOUT, Map.of());
        }
        try {
            return renderWithSlot(request, deadline);
        } finally {
            slots.release();
        }
    }

    private RenderedFile renderWithSlot(RenderRequest request, Instant deadline) {
        Path profile = null;
        Process process = null;
        try {
            profile = Files.createTempDirectory("archboard-render-");
            List<String> cmd = new ArrayList<>(List.of(chromium.toString(), "--headless=new", "--remote-debugging-port=0",
                    "--user-data-dir=" + profile, "--no-first-run", "--no-default-browser-check", "--disable-gpu",
                    "--disable-extensions", "--disable-background-networking", "--disable-sync", "--hide-scrollbars",
                    "--mute-audio", "--force-prefers-reduced-motion"));
            cmd.addAll(extraArgs);
            cmd.add("about:blank");
            process = new ProcessBuilder(cmd).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            URI endpoint = endpoint(process, deadline);
            try (CdpConnection cdp = CdpConnection.open(http, endpoint, Duration.between(Instant.now(), deadline))) {
                return capture(cdp, request, deadline);
            }
        } catch (CdpConnection.CdpException e) {
            throw new RenderException(e.timeout() ? RenderException.TIMEOUT : RenderException.FAILED, Map.of());
        } catch (IOException e) {
            throw new RenderException(RenderException.FAILED, Map.of());
        } finally {
            if (process != null) {
                stop(process);
            }
            deleteQuietly(profile);
        }
    }

    private RenderedFile capture(CdpConnection cdp, RenderRequest request, Instant deadline) throws CdpConnection.CdpException {
        ObjectNode create = CdpConnection.params();
        create.put("url", "about:blank");
        String targetId = cdp.send(null, "Target.createTarget", create, deadline).path("targetId").asString();
        ObjectNode attach = CdpConnection.params();
        attach.put("targetId", targetId);
        attach.put("flatten", true);
        String session = cdp.send(null, "Target.attachToTarget", attach, deadline).path("sessionId").asString();

        int width = Math.max(320, request.width());
        metrics(cdp, session, width, INITIAL_HEIGHT, deadline);
        ObjectNode media = CdpConnection.params();
        media.putArray("features").addObject().put("name", "prefers-reduced-motion").put("value", "reduce");
        cdp.send(session, "Emulation.setEmulatedMedia", media, deadline);

        if (request.locale() != null) {
            locale(cdp, session, request.locale(), deadline);
        }

        ObjectNode nav = CdpConnection.params();
        nav.put("url", url(request.ticket(), request.locale()));
        JsonNode navigated = cdp.send(session, "Page.navigate", nav, deadline);
        if (navigated.hasNonNull("errorText") && !navigated.path("errorText").asString().isEmpty()) {
            throw new RenderException(RenderException.FAILED, Map.of());
        }

        waitReady(cdp, session, deadline);

        JsonNode layout = cdp.send(session, "Page.getLayoutMetrics", null, deadline);
        JsonNode size = layout.has("cssContentSize") ? layout.get("cssContentSize") : layout.path("contentSize");
        int height = Math.max(INITIAL_HEIGHT, (int) Math.ceil(size.path("height").asDouble(INITIAL_HEIGHT)));
        metrics(cdp, session, width, height, deadline);

        if (request.format() == ScheduleFormat.PDF) {
            ObjectNode pdf = CdpConnection.params();
            pdf.put("printBackground", true);
            pdf.put("paperWidth", width / 96.0);
            pdf.put("paperHeight", height / 96.0);
            pdf.put("marginTop", 0).put("marginBottom", 0).put("marginLeft", 0).put("marginRight", 0);
            String data = cdp.send(session, "Page.printToPDF", pdf, deadline).path("data").asString();
            return new RenderedFile(Base64.getDecoder().decode(data), ScheduleFormat.PDF.contentType());
        }
        ObjectNode shot = CdpConnection.params();
        shot.put("format", "png");
        shot.put("captureBeyondViewport", true);
        String data = cdp.send(session, "Page.captureScreenshot", shot, deadline).path("data").asString();
        return new RenderedFile(Base64.getDecoder().decode(data), ScheduleFormat.PNG.contentType());
    }

    private static void metrics(CdpConnection cdp, String session, int width, int height, Instant deadline)
            throws CdpConnection.CdpException {
        ObjectNode m = CdpConnection.params();
        m.put("width", width);
        m.put("height", height);
        m.put("deviceScaleFactor", 1);
        m.put("mobile", false);
        cdp.send(session, "Emulation.setDeviceMetricsOverride", m, deadline);
    }

    private static void waitReady(CdpConnection cdp, String session, Instant deadline) throws CdpConnection.CdpException {
        ObjectNode eval = CdpConnection.params();
        eval.put("expression", PROBE);
        eval.put("returnByValue", true);
        while (Instant.now().isBefore(deadline)) {
            JsonNode value = cdp.send(session, "Runtime.evaluate", eval, deadline).path("result").path("value");
            String state = value.path(0).isString() ? value.path(0).asString() : null;
            if ("ready".equals(state)) {
                return;
            }
            if ("error".equals(state)) {
                String code = value.path(1).isString() ? value.path(1).asString() : RenderException.WIDGET_FAILED;
                throw new RenderException(RenderException.WIDGET_FAILED, Map.of(RenderException.DETAIL_PARAM, code));
            }
            try {
                Thread.sleep(POLL_MILLIS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RenderException(RenderException.FAILED, Map.of());
            }
        }
        throw new RenderException(RenderException.TIMEOUT, Map.of());
    }

    /** Página de desenho com o tíquete no fragmento: o fragmento não vai para o servidor nem para os logs dele. */
    String url(String ticket) {
        return url(ticket, null);
    }

    /** Com o idioma do desenho também no fragmento, para o {@code DashboardSnapshot} (ADR-031, adendo de 22/12/2026). */
    String url(String ticket, String locale) {
        String url = pageUrl + (pageUrl.contains("#") ? "&" : "#") + "ticket=" + URLEncoder.encode(ticket, StandardCharsets.UTF_8);
        return locale == null ? url : url + "&locale=" + URLEncoder.encode(locale, StandardCharsets.UTF_8);
    }

    /**
     * Idioma do navegador para o {@code Intl} da página. Um idioma que o Chromium não conhece não falha o desenho: a
     * página ainda recebe o idioma pelo fragmento.
     */
    private static void locale(CdpConnection cdp, String session, String locale, Instant deadline) throws CdpConnection.CdpException {
        ObjectNode p = CdpConnection.params();
        p.put("locale", locale.replace('-', '_'));
        try {
            cdp.send(session, "Emulation.setLocaleOverride", p, deadline);
        } catch (CdpConnection.CdpException e) {
            if (e.timeout()) {
                throw e;
            }
        }
    }

    /** Lê da saída de erro do Chromium o endereço do protocolo de depuração. */
    private static URI endpoint(Process process, Instant deadline) {
        CompletableFuture<URI> found = new CompletableFuture<>();
        Thread reader = new Thread(() -> {
            try (BufferedReader err = new BufferedReader(new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = err.readLine()) != null) {
                    Matcher m = DEVTOOLS.matcher(line);
                    if (m.find() && !found.isDone()) {
                        found.complete(URI.create(m.group(1)));
                    }
                }
            } catch (IOException e) {
                // o processo terminou
            }
            found.completeExceptionally(new IllegalStateException("Chromium terminou sem abrir o protocolo de depuração"));
        }, "archboard-render-stderr");
        reader.setDaemon(true);
        reader.start();
        try {
            return found.get(Math.max(1, Duration.between(Instant.now(), deadline).toMillis()), TimeUnit.MILLISECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            throw new RenderException(RenderException.TIMEOUT, Map.of());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RenderException(RenderException.FAILED, Map.of());
        } catch (java.util.concurrent.ExecutionException e) {
            throw new RenderException(RenderException.FAILED, Map.of());
        }
    }

    /**
     * Encerra o Chromium e os processos filhos dele, que também gravam no perfil, antes de apagá-lo.
     */
    private static void stop(Process process) {
        List<ProcessHandle> children = process.descendants().toList();
        process.destroy();
        children.forEach(ProcessHandle::destroy);
        try {
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroyForcibly();
            }
            for (ProcessHandle child : children) {
                try {
                    child.onExit().get(2, TimeUnit.SECONDS);
                } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
                    child.destroyForcibly();
                }
            }
        } catch (InterruptedException e) {
            process.destroyForcibly();
            children.forEach(ProcessHandle::destroyForcibly);
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Apaga o perfil temporário sem nunca falhar o desenho: um arquivo que some durante o percurso (o Chromium ainda
     * fechando) é ignorado, e a pasta tem mais duas tentativas. O que sobrar o sistema limpa depois.
     */
    static void deleteQuietly(Path dir) {
        if (dir == null) {
            return;
        }
        for (int attempt = 0; attempt < 3 && Files.exists(dir); attempt++) {
            if (attempt > 0) {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
            try {
                Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                        try {
                            Files.deleteIfExists(file);
                        } catch (IOException e) {
                            // tenta de novo na próxima passada
                        }
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFileFailed(Path file, IOException e) {
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult postVisitDirectory(Path d, IOException e) {
                        try {
                            Files.deleteIfExists(d);
                        } catch (IOException ignored) {
                            // pasta ainda com arquivo novo: próxima passada
                        }
                        return FileVisitResult.CONTINUE;
                    }
                });
            } catch (IOException | UncheckedIOException e) {
                // próxima passada
            }
        }
    }}
