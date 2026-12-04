package tech.integrall.archboard.core.painel;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import tech.integrall.archboard.core.configuracao.SettingException;
import tech.integrall.archboard.core.configuracao.SettingValidator;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.painel.modelo.Dashboard;
import tech.integrall.archboard.core.painel.modelo.Widget;

/**
 * Regra do widget {@code iframe} (RFC-003, seção 4; add-templates-packages-server, A.3): a {@code props.url} é
 * {@code https} e a origem dela está em {@code widgets.iframe-allowed-origins} do tenant. Conferida ao salvar e ao
 * publicar; o visualizador confere de novo antes de abrir.
 */
public final class IframeOrigins {

    /** Tipo do widget. */
    public static final String TYPE = "iframe";

    /**
     * Regra dos parâmetros de origem ({@code widgets.iframe-allowed-origins} e {@code embed.allowed-origins}): cada item
     * é uma origem {@code https://host[:porta]}, sem caminho.
     */
    public static final SettingValidator VALIDATOR = (tenantId, key, value) -> {
        if ((key != SettingsCatalog.WIDGETS_IFRAME_ALLOWED_ORIGINS && key != SettingsCatalog.EMBED_ALLOWED_ORIGINS)
                || !(value instanceof List<?> list)) {
            return;
        }
        for (Object item : list) {
            String s = item == null ? "" : item.toString().strip();
            Optional<String> o = origin(s);
            // Só a origem: "https://a.com/caminho" não é aceito, para o autor não achar que limitou ao caminho.
            if (o.isEmpty() || !o.get().equals(s.toLowerCase(Locale.ROOT).replaceAll("/$", ""))) {
                throw new SettingException(SettingException.INVALID_VALUE, Map.of("key", key.key(), "type", key.type().name(), "value", s));
            }
        }
    };

    private IframeOrigins() {
    }

    /** A origem normalizada ({@code https://host[:porta]}, minúscula, sem porta 443); vazio se não é {@code https}. */
    public static Optional<String> origin(String url) {
        if (url == null || url.isBlank()) {
            return Optional.empty();
        }
        try {
            URI u = new URI(url.strip());
            if (!"https".equalsIgnoreCase(u.getScheme()) || u.getHost() == null || u.getRawUserInfo() != null) {
                return Optional.empty();
            }
            int port = u.getPort();
            return Optional.of("https://" + u.getHost().toLowerCase(Locale.ROOT) + (port == -1 || port == 443 ? "" : ":" + port));
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
    }

    /** A url pode abrir com as origens permitidas? */
    public static boolean allowed(String url, List<String> allowedOrigins) {
        Optional<String> o = origin(url);
        return o.isPresent() && allowedOrigins.stream().map(IframeOrigins::origin).anyMatch(o::equals);
    }

    /** Violações dos widgets {@code iframe} do painel; url ausente não é violação (o widget fica vazio). */
    public static List<Violation> check(Dashboard dashboard, List<String> allowedOrigins) {
        List<Violation> out = new ArrayList<>();
        List<Widget> widgets = dashboard.getWidgets() == null ? List.of() : dashboard.getWidgets();
        for (int i = 0; i < widgets.size(); i++) {
            Widget w = widgets.get(i);
            if (!TYPE.equals(w.getType()) || w.getProps() == null || w.getProps().get("url") == null) {
                continue;
            }
            Object url = w.getProps().get("url");
            if (!(url instanceof String s) || !allowed(s, allowedOrigins)) {
                out.add(new Violation("$.widgets[" + i + "].props.url", ViolationCodes.IFRAME_ORIGIN,
                        Map.of("value", String.valueOf(url), "allowed", allowedOrigins,
                                "setting", SettingsCatalog.WIDGETS_IFRAME_ALLOWED_ORIGINS.key())));
            }
        }
        return out;
    }
}
