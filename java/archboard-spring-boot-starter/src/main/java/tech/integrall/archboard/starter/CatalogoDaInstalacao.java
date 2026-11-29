package tech.integrall.archboard.starter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName;
import org.springframework.boot.context.properties.source.ConfigurationPropertySource;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.context.properties.source.IterableConfigurationPropertySource;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.SettingKey;
import tech.integrall.archboard.core.configuracao.SettingLevel;
import tech.integrall.archboard.core.configuracao.SettingType;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;

/**
 * Única leitura de configuração do ArchBoard no Spring (ADR-015; tarefa 5.5): lê do {@link Environment}
 * só as chaves do catálogo, sob {@code archboard.}, e recusa chave desconhecida declarada em arquivo de
 * configuração ou propriedade de sistema.
 *
 * <p>Variáveis de ambiente valem para as chaves do catálogo pela regra de nomes do Spring Boot (por
 * exemplo, {@code ARCHBOARD_SECRETS_MASTERKEY} para {@code archboard.secrets.master-key}). Elas não
 * entram na procura de chave desconhecida, porque a tradução de nome de variável é ambígua.
 */
final class CatalogoDaInstalacao {

    static final String PREFIX = "archboard";

    private CatalogoDaInstalacao() {
    }

    static InstallationSettings ler(Environment environment) {
        Binder binder = Binder.get(environment);
        Map<String, Object> raw = new LinkedHashMap<>();

        for (String declared : declaredNames(environment)) {
            if (declared.startsWith(SettingsCatalog.TENANT_DEFAULTS_PREFIX)) {
                String tenantKey = declared.substring(SettingsCatalog.TENANT_DEFAULTS_PREFIX.length());
                SettingKey<?> key = SettingsCatalog.find(tenantKey).orElse(null);
                Object value = key == null ? binder.bind(PREFIX + "." + declared, String.class).orElse("")
                        : bind(binder, PREFIX + "." + declared, key);
                raw.put(declared, value);
            } else if (SettingsCatalog.find(declared).isEmpty()) {
                // Recusada pelo núcleo, com a chave na mensagem.
                raw.put(declared, "");
            }
        }
        for (SettingKey<?> key : SettingsCatalog.all()) {
            if (key.level() != SettingLevel.INSTALLATION) {
                continue;
            }
            Object value = bind(binder, PREFIX + "." + key.key(), key);
            if (value != null) {
                raw.put(key.key(), value);
            }
        }
        return InstallationSettings.from(raw);
    }

    private static Object bind(Binder binder, String name, SettingKey<?> key) {
        if (key.type() == SettingType.LIST) {
            return binder.bind(name, Bindable.listOf(String.class)).orElse(null);
        }
        return binder.bind(name, String.class).orElse(null);
    }

    /** Nomes sob {@code archboard.} declarados em arquivo ou propriedade de sistema, sem índice de lista. */
    private static Set<String> declaredNames(Environment environment) {
        Set<String> names = new LinkedHashSet<>();
        if (!(environment instanceof ConfigurableEnvironment configurable)) {
            return names;
        }
        ConfigurationPropertyName root = ConfigurationPropertyName.of(PREFIX);
        for (ConfigurationPropertySource source : ConfigurationPropertySources.get(configurable)) {
            if (isSystemEnvironment(source) || !(source instanceof IterableConfigurationPropertySource iterable)) {
                continue;
            }
            iterable.stream().filter(root::isAncestorOf).forEach(name -> {
                List<String> elements = new ArrayList<>();
                for (int i = 1; i < name.getNumberOfElements(); i++) {
                    if (!name.isNumericIndex(i)) {
                        elements.add(name.getElement(i, ConfigurationPropertyName.Form.DASHED));
                    }
                }
                names.add(String.join(".", elements));
            });
        }
        return names;
    }

    private static boolean isSystemEnvironment(ConfigurationPropertySource source) {
        return source.getUnderlyingSource() instanceof PropertySource<?> ps
                && StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME.equals(ps.getName());
    }
}
