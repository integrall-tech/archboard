package tech.integrall.archboard.core.agenda;

import java.net.URI;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Map;
import tech.integrall.archboard.core.configuracao.SettingException;
import tech.integrall.archboard.core.configuracao.SettingKey;
import tech.integrall.archboard.core.configuracao.SettingValidator;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;

/**
 * Regras dos parâmetros de texto do envio agendado (RFC-005, "Envio agendado"): {@code schedule.timezone} é um fuso
 * IANA, e {@code schedule.open-url} é um endereço absoluto {@code http} ou {@code https}.
 */
public final class ScheduleSettingsValidator {

    public static final SettingValidator VALIDATOR = ScheduleSettingsValidator::check;

    private ScheduleSettingsValidator() {
    }

    private static void check(String tenantId, SettingKey<?> key, Object value) {
        if (!(value instanceof String s) || s.isBlank()) {
            return;
        }
        if (key == SettingsCatalog.SCHEDULE_TIMEZONE && zone(s) == null) {
            throw invalid(key, s);
        }
        if (key == SettingsCatalog.SCHEDULE_OPEN_URL && !openUrl(s)) {
            throw invalid(key, s);
        }
    }

    /** O fuso, ou {@code null} se o texto não é um fuso IANA ({@code America/Sao_Paulo}, {@code UTC}). */
    public static ZoneId zone(String text) {
        try {
            return text.contains("/") || text.equals("UTC") ? ZoneId.of(text) : null;
        } catch (DateTimeException e) {
            return null;
        }
    }

    private static boolean openUrl(String text) {
        try {
            URI uri = URI.create(text.replace("{dashboardId}", "x").replace("{releaseId}", "x"));
            return uri.isAbsolute() && ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()))
                    && uri.getHost() != null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static SettingException invalid(SettingKey<?> key, String value) {
        return new SettingException(SettingException.INVALID_VALUE,
                Map.of("key", key.key(), "type", key.type().name(), "value", value));
    }
}
