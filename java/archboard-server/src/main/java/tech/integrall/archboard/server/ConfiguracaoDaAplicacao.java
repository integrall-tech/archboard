package tech.integrall.archboard.server;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;

/**
 * O que a aplicação web precisa antes do login (ADR-027, item 3): o prefixo da API e o provedor OIDC com o cliente
 * público. Sem segredo nem dado de tenant; por isso não pede token.
 */
@RestController
public class ConfiguracaoDaAplicacao {

    private final InstallationSettings installation;

    public ConfiguracaoDaAplicacao(InstallationSettings installation) {
        this.installation = installation;
    }

    @GetMapping("/config.json")
    public ResponseEntity<Map<String, Object>> config() {
        Map<String, Object> oidc = new LinkedHashMap<>();
        oidc.put("issuer", installation.get(SettingsCatalog.SERVER_OIDC_ISSUER));
        oidc.put("clientId", installation.get(SettingsCatalog.SERVER_OIDC_CLIENT_ID));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("apiBaseUrl", installation.get(SettingsCatalog.API_PATH));
        body.put("oidc", oidc);
        return ResponseEntity.ok().cacheControl(CacheControl.noCache()).body(body);
    }
}
