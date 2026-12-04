package tech.integrall.archboard.server;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import tech.integrall.archboard.core.arquivos.AssetService;
import tech.integrall.archboard.core.escopo.RequestContext;
import tech.integrall.archboard.core.incorporacao.EmbedException;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * O que um token de incorporação abre (adendo da D.5 ao ADR-027): só a leitura da publicação alvo. Qualquer outra rota,
 * ou outra publicação, é {@code embed.out-of-target} (403).
 * <ul>
 *   <li>{@code GET /releases/{alvo}} e {@code GET /settings/viewer};</li>
 *   <li>{@code POST /data} com {@code releaseId} igual ao alvo e sem {@code dashboardId} (corpo relido de
 *       {@link CorpoRelivel});</li>
 *   <li>{@code GET /streams/{dataset}?releaseId={alvo}};</li>
 *   <li>{@code GET /assets/{id}} só para arquivos que um {@code image} da publicação alvo referencia.</li>
 * </ul>
 */
public final class AcessoDeIncorporacao {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final String apiPath;
    private final DashboardStore dashboards;

    public AcessoDeIncorporacao(String apiPath, DashboardStore dashboards) {
        this.apiPath = apiPath;
        this.dashboards = dashboards;
    }

    public void check(RequestContext request, EmbedTokens.Claims claims) {
        String alvo = claims.releaseId();
        String path = request.path();
        if (!path.startsWith(apiPath + "/")) {
            throw fora();
        }
        String rota = path.substring(apiPath.length());
        String metodo = request.method();
        if ("GET".equals(metodo) && (rota.equals("/releases/" + alvo) || rota.equals("/settings/viewer"))) {
            return;
        }
        if ("GET".equals(metodo) && rota.startsWith("/streams/")
                && alvo.equals(request.nativeRequest(HttpServletRequest.class).map(r -> r.getParameter("releaseId")).orElse(null))) {
            return;
        }
        if ("POST".equals(metodo) && rota.equals("/data")) {
            JsonNode corpo = request.nativeRequest(HttpServletRequest.class)
                    .map(r -> org.springframework.web.util.WebUtils.getNativeRequest(r, CorpoRelivel.Requisicao.class))
                    .map(r -> JSON.readTree(new String(r.corpo(), StandardCharsets.UTF_8))).orElse(null);
            if (corpo != null && alvo.equals(corpo.path("releaseId").asString(null)) && corpo.path("dashboardId").isMissingNode()) {
                return;
            }
            throw fora();
        }
        if ("GET".equals(metodo) && rota.startsWith("/assets/")) {
            String id = rota.substring("/assets/".length());
            boolean naPublicacao = dashboards.release(claims.scope().tenantId(), alvo)
                    .map(r -> AssetService.referencedImages(r.documentJson()).contains(id)).orElse(false);
            if (naPublicacao) {
                return;
            }
        }
        throw fora();
    }

    private static EmbedException fora() {
        return new EmbedException(EmbedException.OUT_OF_TARGET, Map.of());
    }
}
