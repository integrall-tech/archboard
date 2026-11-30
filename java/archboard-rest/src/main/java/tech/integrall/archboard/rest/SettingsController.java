package tech.integrall.archboard.rest;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tech.integrall.archboard.core.configuracao.SettingException;
import tech.integrall.archboard.core.configuracao.SettingView;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.escopo.Scope;
import tools.jackson.databind.JsonNode;

/**
 * {@code GET /settings} e {@code PUT /settings/{chave}} (RFC-005, seção 6; tarefa 5.4). Só traduz HTTP:
 * a regra está em {@link TenantSettings}.
 */
@ArchBoardApi
@RestController
@RequestMapping("/settings")
public class SettingsController {

    private final TenantSettings settings;

    public SettingsController(TenantSettings settings) {
        this.settings = settings;
    }

    @GetMapping
    public List<SettingView> list(Scope scope) {
        return settings.describe(scope);
    }

    /** Valores efetivos que o editor usa, para quem edita painéis (ADR-023). */
    @GetMapping("/effective")
    public java.util.Map<String, JsonNode> effective(Scope scope) {
        return settings.effectiveForEditor(scope);
    }

    /** Corpo {@code {"value": ...}}, com o valor no formato JSON do tipo da chave. */
    @PutMapping("/{key}")
    public SettingView put(Scope scope, @PathVariable("key") String key, @RequestBody JsonNode body) {
        JsonNode value = body == null ? null : body.get("value");
        if (value == null) {
            throw new SettingException(SettingException.INVALID_VALUE, java.util.Map.of("key", key, "type", "value"));
        }
        settings.set(scope, key, value);
        return settings.describe(scope).stream().filter(v -> v.key().equals(key)).findFirst().orElseThrow();
    }
}
