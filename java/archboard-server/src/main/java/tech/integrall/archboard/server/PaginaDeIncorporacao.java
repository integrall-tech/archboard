package tech.integrall.archboard.server;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.painel.IframeOrigins;

/**
 * Página de incorporação {@code /embed?tenant=<id>#t=<token>&r=<publicação>} (ADR-027, item 5). O token fica no
 * fragmento e não chega ao servidor; o tenant vem na consulta só para o {@code frame-ancestors}, com as origens de
 * {@code embed.allowed-origins}. Sem origem cadastrada, a página não abre em iframe.
 */
@RestController
public class PaginaDeIncorporacao {

    private static final Pattern TENANT = Pattern.compile("[A-Za-z0-9._:-]{1,100}");

    private final TenantSettings settings;
    private final Path webDir;

    /** @param webDir onde está o build de {@code web/archboard-web} ({@code ARCHBOARD_WEB_DIR}) */
    public PaginaDeIncorporacao(TenantSettings settings,
                                @org.springframework.beans.factory.annotation.Value("${ARCHBOARD_WEB_DIR:/app/web}") String webDir) {
        this.settings = settings;
        this.webDir = Path.of(webDir);
    }

    @GetMapping(value = "/embed", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<byte[]> page(@RequestParam(value = "tenant", required = false) String tenant) throws IOException {
        Path html = webDir.resolve("embed.html");
        if (!Files.isRegularFile(html)) {
            return ResponseEntity.notFound().build();
        }
        List<String> origens = tenant == null || !TENANT.matcher(tenant).matches() ? List.of()
                : settings.get(tenant, SettingsCatalog.EMBED_ALLOWED_ORIGINS).stream()
                        .map(IframeOrigins::origin).flatMap(java.util.Optional::stream).distinct().toList();
        String ancestrais = origens.isEmpty() ? "'none'" : String.join(" ", origens);
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).cacheControl(CacheControl.noStore())
                .header("Content-Security-Policy", "frame-ancestors " + ancestrais)
                .header("Referrer-Policy", "no-referrer")
                .body(Files.readAllBytes(html));
    }
}
