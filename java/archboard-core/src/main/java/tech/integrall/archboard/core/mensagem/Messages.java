package tech.integrall.archboard.core.mensagem;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Textos do servidor por código estável, nos idiomas de {@code archboard.locales} (RFC-001, seção 5;
 * constituição, qualidade 3). Os textos ficam em resource bundles, nunca no código. Os parâmetros do
 * erro entram pelo nome: {@code {ceiling}}.
 */
public final class Messages {

    private static final String BUNDLE = "tech.integrall.archboard.core.mensagem.mensagens";
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([A-Za-z0-9_]+)}");

    private final List<Locale> locales;
    private final Locale defaultLocale;

    /**
     * @param locales       idiomas da instalação, em etiqueta BCP 47 ({@code pt-BR})
     * @param defaultLocale idioma quando a requisição não pede nenhum dos disponíveis
     */
    public Messages(List<String> locales, String defaultLocale) {
        this.locales = locales.stream().map(Locale::forLanguageTag).toList();
        this.defaultLocale = Locale.forLanguageTag(defaultLocale);
    }

    /** Escolhe o idioma pelo cabeçalho {@code Accept-Language}; sem cabeçalho ou sem casamento, o padrão. */
    public Locale choose(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return defaultLocale;
        }
        try {
            List<Locale.LanguageRange> ranges = Locale.LanguageRange.parse(acceptLanguage);
            Locale exact = Locale.lookup(ranges, locales);
            if (exact != null) {
                return exact;
            }
            // "es-AR" casa com "es"; "pt" casa com "pt-BR".
            for (Locale.LanguageRange range : ranges) {
                String lang = Locale.forLanguageTag(range.getRange()).getLanguage();
                for (Locale l : locales) {
                    if (l.getLanguage().equals(lang)) {
                        return l;
                    }
                }
            }
        } catch (IllegalArgumentException e) {
            return defaultLocale;
        }
        return defaultLocale;
    }

    /** Texto do código no idioma; sem tradução, o próprio código. */
    public String text(String code, Map<String, Object> params, Locale locale) {
        String template;
        try {
            template = ResourceBundle.getBundle(BUNDLE, locale, ResourceBundle.Control.getNoFallbackControl(
                    ResourceBundle.Control.FORMAT_PROPERTIES)).getString(code);
        } catch (MissingResourceException e) {
            return code;
        }
        Matcher m = PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            Object value = params.get(m.group(1));
            m.appendReplacement(out, Matcher.quoteReplacement(value == null ? m.group(0) : format(value)));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static String format(Object value) {
        if (value instanceof List<?> list) {
            List<String> parts = new ArrayList<>();
            list.forEach(o -> parts.add(String.valueOf(o)));
            return String.join(", ", parts);
        }
        return String.valueOf(value);
    }
}
