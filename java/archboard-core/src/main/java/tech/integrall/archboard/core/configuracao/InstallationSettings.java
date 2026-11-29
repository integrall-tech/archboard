package tech.integrall.archboard.core.configuracao;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Valores do nível de instalação (RFC-005, seção 2) e padrões de instalação para chaves de tenant
 * ({@code tenant-defaults.<chave>}, seção 3.1). Montado uma vez, na subida, a partir do que estiver sob
 * {@code archboard.}; qualquer erro impede a aplicação de subir.
 */
public final class InstallationSettings {

    private static final Pattern SCHEMA_NAME = Pattern.compile("[a-z_][a-z0-9_]{0,62}");

    private final Map<String, Object> values;
    private final Map<String, Object> tenantDefaults;

    private InstallationSettings(Map<String, Object> values, Map<String, Object> tenantDefaults) {
        this.values = values;
        this.tenantDefaults = tenantDefaults;
    }

    /** Só os padrões do catálogo. */
    public static InstallationSettings defaults() {
        return from(Map.of());
    }

    /**
     * @param raw chaves sem o prefixo {@code archboard.}; valores em texto ou lista de textos
     * @throws SettingException chave desconhecida, valor inválido ou padrão de tenant fora do limite
     */
    public static InstallationSettings from(Map<String, ?> raw) {
        Map<String, Object> values = new LinkedHashMap<>();
        Map<String, Object> rawTenantDefaults = new LinkedHashMap<>();
        raw.forEach((name, value) -> {
            if (name.startsWith(SettingsCatalog.TENANT_DEFAULTS_PREFIX)) {
                rawTenantDefaults.put(name.substring(SettingsCatalog.TENANT_DEFAULTS_PREFIX.length()), value);
                return;
            }
            SettingKey<?> key = SettingsCatalog.find(name).orElseThrow(() -> SettingException.unknown(name));
            if (key.level() != SettingLevel.INSTALLATION) {
                throw new SettingException(SettingException.NOT_TENANT_LEVEL, Map.of("key", name));
            }
            values.put(name, SettingValues.fromConfig(key, value));
        });
        for (SettingKey<?> key : SettingsCatalog.all()) {
            if (key.level() == SettingLevel.INSTALLATION && !values.containsKey(key.key()) && key.defaultValue() != null) {
                values.put(key.key(), key.defaultValue());
            }
        }
        checkCrossRules(values);

        InstallationSettings partial = new InstallationSettings(Map.copyOf(values), Map.of());
        Map<String, Object> tenantDefaults = new LinkedHashMap<>();
        rawTenantDefaults.forEach((name, value) -> {
            SettingKey<?> key = SettingsCatalog.find(name)
                    .orElseThrow(() -> SettingException.unknown(SettingsCatalog.TENANT_DEFAULTS_PREFIX + name));
            if (key.level() != SettingLevel.TENANT) {
                throw new SettingException(SettingException.NOT_TENANT_LEVEL,
                        Map.of("key", SettingsCatalog.TENANT_DEFAULTS_PREFIX + name));
            }
            Object parsed = SettingValues.fromConfig(key, value);
            partial.checkLimit(key, parsed);
            tenantDefaults.put(name, parsed);
        });
        return new InstallationSettings(Map.copyOf(values), Map.copyOf(tenantDefaults));
    }

    private static void checkCrossRules(Map<String, Object> values) {
        String schema = (String) values.get(SettingsCatalog.SCHEMA.key());
        if (!SCHEMA_NAME.matcher(schema).matches()) {
            throw SettingException.invalid(SettingsCatalog.SCHEMA);
        }
        String apiPath = (String) values.get(SettingsCatalog.API_PATH.key());
        if (!apiPath.startsWith("/") || apiPath.endsWith("/")) {
            throw SettingException.invalid(SettingsCatalog.API_PATH);
        }
        @SuppressWarnings("unchecked")
        List<String> locales = (List<String>) values.get(SettingsCatalog.LOCALES.key());
        if (locales.isEmpty()) {
            throw SettingException.invalid(SettingsCatalog.LOCALES);
        }
        Object defaultLocale = values.get(SettingsCatalog.DEFAULT_LOCALE.key());
        if (!locales.contains(defaultLocale)) {
            throw new SettingException(SettingException.NOT_ALLOWED,
                    Map.of("key", SettingsCatalog.DEFAULT_LOCALE.key(), "allowed", locales));
        }
    }

    /** Valor de uma chave de instalação; {@code null} quando a chave não tem padrão nem valor. */
    @SuppressWarnings("unchecked")
    public <T> T get(SettingKey<T> key) {
        requireLevel(key, SettingLevel.INSTALLATION);
        return (T) values.get(key.key());
    }

    /** Padrão da instalação para uma chave de tenant, se definido. */
    public Optional<Object> tenantDefault(SettingKey<?> key) {
        requireLevel(key, SettingLevel.TENANT);
        return Optional.ofNullable(tenantDefaults.get(key.key()));
    }

    /** Valor do limite da instalação para uma chave de tenant, se ela tem limite. */
    public Optional<Object> limitValue(SettingKey<?> key) {
        return key.limitOpt().map(l -> values.get(l.installationKey()));
    }

    /** Recusa valor de tenant fora do teto ou do piso da instalação. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void checkLimit(SettingKey<?> key, Object value) {
        if (key.limit() == null) {
            return;
        }
        Comparable limit = (Comparable) values.get(key.limit().installationKey());
        SettingKey<?> limitKey = SettingsCatalog.find(key.limit().installationKey()).orElseThrow();
        int cmp = ((Comparable) value).compareTo(limit);
        if (key.limit().kind() == Limit.Kind.CEILING && cmp > 0) {
            throw new SettingException(SettingException.ABOVE_CEILING, Map.of("key", key.key(),
                    "ceiling", SettingValues.display(limitKey, limit), "ceilingKey", limitKey.key()));
        }
        if (key.limit().kind() == Limit.Kind.FLOOR && cmp < 0) {
            throw new SettingException(SettingException.BELOW_FLOOR, Map.of("key", key.key(),
                    "floor", SettingValues.display(limitKey, limit), "floorKey", limitKey.key()));
        }
    }

    /** Traz para dentro do limite: usado na resolução, para padrões que a instalação apertou. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public Object clamp(SettingKey<?> key, Object value) {
        if (key.limit() == null || value == null) {
            return value;
        }
        Comparable limit = (Comparable) values.get(key.limit().installationKey());
        int cmp = ((Comparable) value).compareTo(limit);
        if (key.limit().kind() == Limit.Kind.CEILING) {
            return cmp > 0 ? limit : value;
        }
        return cmp < 0 ? limit : value;
    }

    private static void requireLevel(SettingKey<?> key, SettingLevel level) {
        Objects.requireNonNull(key, "key");
        if (key.level() != level) {
            throw new IllegalArgumentException(key.key() + " não é de nível " + level);
        }
    }
}
