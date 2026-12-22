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
 * {@code GET /settings}, {@code PUT /settings/{chave}}, {@code /settings/effective} e {@code /settings/viewer}
 * (RFC-005, seção 6; ADR-023). Só traduz HTTP:
 * a regra está em {@link TenantSettings}.
 */
@ArchBoardApi
@RestController
@RequestMapping("/settings")
public class SettingsController {

    private final TenantSettings settings;
    /** Sem assistente na instalação, o editor recebe {@code assistant.enabled} falso (ADR-026, item 5). */
    private final tech.integrall.archboard.core.assistente.AssistantService assistants;

    /** Sem agenda disponível, {@code schedule.enabled} efetivo vai falso (spec scheduled-delivery, "Disponibilidade"). */
    private tech.integrall.archboard.core.agenda.ScheduleService schedules;

    public SettingsController(TenantSettings settings) {
        this(settings, null);
    }

    /** Liga a informação da agenda em {@code /settings/effective}. */
    public SettingsController withSchedules(tech.integrall.archboard.core.agenda.ScheduleService schedules) {
        this.schedules = schedules;
        return this;
    }

    public SettingsController(TenantSettings settings, tech.integrall.archboard.core.assistente.AssistantService assistants) {
        this.assistants = assistants;
        this.settings = settings;
    }

    @GetMapping
    public List<SettingView> list(Scope scope) {
        return settings.describe(scope);
    }

    /** Valores efetivos que o editor usa, para quem edita painéis (ADR-023). */
    @GetMapping("/effective")
    public java.util.Map<String, JsonNode> effective(Scope scope) {
        java.util.Map<String, JsonNode> values = new java.util.LinkedHashMap<>(settings.effectiveForEditor(scope));
        if (assistants != null) {
            assistants.applyAvailability(scope.tenantId(), values);
        }
        values.put(tech.integrall.archboard.core.configuracao.SettingsCatalog.SCHEDULE_ENABLED.key(),
                tools.jackson.databind.node.BooleanNode.valueOf(schedules != null && schedules.available(scope.tenantId())));
        return values;
    }

    /** Valores efetivos que o visualizador usa, para quem vê painéis (ADR-023, adendo). */
    @GetMapping("/viewer")
    public java.util.Map<String, JsonNode> viewer(Scope scope) {
        return settings.effectiveForViewer(scope);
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
