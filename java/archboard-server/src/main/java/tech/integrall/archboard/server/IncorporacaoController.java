package tech.integrall.archboard.server;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tech.integrall.archboard.core.erro.NotFoundException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.incorporacao.EmbedException;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.armazenamento.DashboardRelease;
import tech.integrall.archboard.rest.ArchBoardApi;
import tools.jackson.databind.JsonNode;

/**
 * Emissão do token de incorporação (ADR-027, item 5): o produto chamador troca o JWT do usuário por um token curto,
 * válido só para uma publicação que o usuário pode ver. Um slot vira a publicação concreta na emissão.
 */
@ArchBoardApi
@RestController
public class IncorporacaoController {

    /** Token, publicação, validade e o endereço da página para o {@code src} do iframe. */
    public record EmbedTokenView(String token, String releaseId, Instant expiresAt, String url) {
    }

    private final EmbedTokens tokens;
    private final DashboardService dashboards;

    public IncorporacaoController(EmbedTokens tokens, DashboardService dashboards) {
        this.tokens = tokens;
        this.dashboards = dashboards;
    }

    /** Corpo: {@code {"releaseId": "..."}} ou {@code {"slot": "..."}}. */
    @PostMapping("/embed/tokens")
    public ResponseEntity<EmbedTokenView> issue(Scope scope, @RequestBody JsonNode body) {
        if (!tokens.available()) {
            throw new EmbedException(EmbedException.UNAVAILABLE, Map.of());
        }
        String releaseId = body.path("releaseId").isString() ? body.path("releaseId").asString() : null;
        String slot = body.path("slot").isString() ? body.path("slot").asString() : null;
        if ((releaseId == null) == (slot == null)) {
            throw new EmbedException(EmbedException.TARGET_INVALID, Map.of());
        }
        DashboardRelease release = releaseId != null ? dashboards.release(scope, releaseId)
                : dashboards.releaseInSlot(scope, slot).orElseThrow(() -> new NotFoundException("release", slot));
        EmbedTokens.Issued t = tokens.issue(scope, release.id());
        String url = "/embed?tenant=" + URLEncoder.encode(scope.tenantId(), StandardCharsets.UTF_8)
                + "#t=" + t.token() + "&r=" + URLEncoder.encode(release.id(), StandardCharsets.UTF_8);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new EmbedTokenView(t.token(), release.id(), t.expiresAt(), url));
    }
}
