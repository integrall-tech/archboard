package tech.integrall.archboard.core.configuracao;

import java.time.Instant;

/** Evento de alteração de parâmetro de tenant (RFC-005, seção 5; ADR-015, item 6). */
public record SettingChange(String tenantId, String key, Object previous, Object current, String actor, Instant at) {
}
