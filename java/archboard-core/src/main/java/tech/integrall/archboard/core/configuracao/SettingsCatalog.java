package tech.integrall.archboard.core.configuracao;

import static tech.integrall.archboard.core.configuracao.SettingLevel.INSTALLATION;
import static tech.integrall.archboard.core.configuracao.SettingLevel.TENANT;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Catálogo único de parâmetros do ArchBoard (ADR-015, RFC-005). É a única porta de configuração: o
 * código não lê propriedade solta, e chave fora daqui é recusada.
 *
 * <p>Padrões e níveis são os da RFC-005. Os mínimos ({@code min}) completam a "faixa válida" que a
 * RFC exige e não detalha [inferência: escolhidos para recusar valor sem sentido, como zero linhas ou
 * duração negativa]; o mínimo de {@code editor.undo-steps} vem da spec do designer (100 passos).
 *
 * <p>As invariantes de segurança da constituição não têm chave aqui (spec configuration, requisito
 * "Invariantes de segurança sem chave de configuração").
 */
public final class SettingsCatalog {

    private static final String G_INSTALACAO = "instalacao";
    private static final String G_DADOS = "dados";
    private static final String G_EDITOR = "editor";
    /** Grupo "Editor e layout" da RFC-005. */
    public static final String GROUP_EDITOR = G_EDITOR;
    private static final String G_INTERACOES = "interacoes";
    private static final String G_PUBLICACAO = "publicacao";
    private static final String G_ENVIO = "envio";

    private static final Map<String, SettingKey<?>> BY_KEY = new LinkedHashMap<>();

    // ---------------------------------------------------------------------------------------------
    // Instalação (RFC-005, seção 2)

    public static final SettingKey<String> SCHEMA = text(INSTALLATION, G_INSTALACAO, "schema", "archboard");
    public static final SettingKey<String> API_PATH = text(INSTALLATION, G_INSTALACAO, "api-path", "/api/archboard/v1");
    public static final SettingKey<List<String>> LOCALES = list(INSTALLATION, G_INSTALACAO, "locales",
            List.of("pt-BR", "en-US", "es"), Set.of());
    public static final SettingKey<String> DEFAULT_LOCALE = text(INSTALLATION, G_INSTALACAO, "default-locale", "pt-BR");
    public static final SettingKey<String> STREAM_TRANSPORT = choice(INSTALLATION, G_INSTALACAO, "stream.transport", "sse",
            "sse", "websocket");
    public static final SettingKey<Duration> STREAM_GRACE_PERIOD = duration(INSTALLATION, G_INSTALACAO,
            "stream.grace-period", "30s", "0s", null);
    public static final SettingKey<Integer> DATA_MAX_ROWS_CEILING = integer(INSTALLATION, G_INSTALACAO,
            "data.max-rows-ceiling", 50000, 1, null);
    public static final SettingKey<Duration> DATA_TIMEOUT_CEILING = duration(INSTALLATION, G_INSTALACAO,
            "data.timeout-ceiling", "60s", "1s", null);
    public static final SettingKey<Duration> DATA_MIN_REFRESH_FLOOR = duration(INSTALLATION, G_INSTALACAO,
            "data.min-refresh-floor", "10s", "1s", null);
    public static final SettingKey<String> CACHE_STORE = choice(INSTALLATION, G_INSTALACAO, "cache.store", "memory",
            "memory", "redis", "custom");
    /**
     * Onde ficam imagens e fontes: {@code database} (padrão, no banco do ArchBoard) ou {@code custom} (loja do
     * hospedeiro). {@code disk} e {@code s3} ainda não existem e recusam a subida (RFC-003, seção 4).
     */
    public static final SettingKey<String> ASSETS_STORE = choice(INSTALLATION, G_INSTALACAO, "assets.store", "database",
            "database", "disk", "s3", "custom");
    public static final SettingKey<ByteSize> ASSETS_MAX_SIZE = size(INSTALLATION, G_INSTALACAO, "assets.max-size", "5MB");
    public static final SettingKey<ByteSize> PACKAGES_MAX_SIZE = size(INSTALLATION, G_INSTALACAO, "packages.max-size", "50MB");
    /** Leitura segura do pacote (ADR-012, adendo de 04/12/2026, item 4). */
    public static final SettingKey<Integer> PACKAGES_MAX_ENTRIES = integer(INSTALLATION, G_INSTALACAO, "packages.max-entries", 1000, 1, null);
    public static final SettingKey<ByteSize> PACKAGES_MAX_UNCOMPRESSED_SIZE = size(INSTALLATION, G_INSTALACAO,
            "packages.max-uncompressed-size", "200MB");
    public static final SettingKey<Integer> PACKAGES_MAX_COMPRESSION_RATIO = integer(INSTALLATION, G_INSTALACAO,
            "packages.max-compression-ratio", 100, 1, null);
    /** Tamanho máximo da resposta de um dataset {@code http} (ADR-025). */
    public static final SettingKey<ByteSize> HTTP_MAX_RESPONSE_SIZE = size(INSTALLATION, G_INSTALACAO, "http.max-response-size", "5MB");
    public static final SettingKey<Boolean> SECURITY_BLOCK_PRIVATE_HOSTS = bool(INSTALLATION, G_INSTALACAO,
            "security.block-private-hosts", true);
    public static final SettingKey<Boolean> ASSISTANT_AVAILABLE = bool(INSTALLATION, G_INSTALACAO, "assistant.available", true);
    /** Chave do provedor de modelo da implementação padrão (ADR-026). Vem de variável de ambiente; nunca sai do servidor. */
    public static final SettingKey<String> ASSISTANT_API_KEY = register(new SettingKey<>("assistant.api-key",
            INSTALLATION, SettingType.TEXT, G_INSTALACAO, null, null, Set.of(), null, true));
    public static final SettingKey<String> ASSISTANT_BASE_URL = text(INSTALLATION, G_INSTALACAO, "assistant.base-url",
            "https://openrouter.ai/api/v1");
    public static final SettingKey<String> ASSISTANT_DEFAULT_PROVIDER = text(INSTALLATION, G_INSTALACAO,
            "assistant.default-provider", "openrouter");
    public static final SettingKey<String> ASSISTANT_DEFAULT_MODEL = text(INSTALLATION, G_INSTALACAO,
            "assistant.default-model", "anthropic/claude-haiku-5.5");
    /** Modelos que o tenant pode escolher em {@code assistant.model} (ADR-026). */
    public static final SettingKey<List<String>> ASSISTANT_MODELS = list(INSTALLATION, G_INSTALACAO, "assistant.models",
            List.of("anthropic/claude-haiku-5.5", "google/gemini-2.5-flash-lite"), Set.of());
    /**
     * Modo serviço (ADR-027, item 1): emissores de JWT aceitos pelo {@code archboard-server}, por URL. As chaves vêm do
     * JWKS que a descoberta OIDC do emissor publica. Vazio: nenhum token é aceito.
     */
    public static final SettingKey<List<String>> SERVER_JWT_ISSUERS = list(INSTALLATION, G_INSTALACAO, "server.jwt.issuers",
            List.of(), Set.of());
    /** Público ({@code aud}) que o token precisa trazer; vazio, o público não é conferido. */
    public static final SettingKey<String> SERVER_JWT_AUDIENCE = text(INSTALLATION, G_INSTALACAO, "server.jwt.audience", null);
    /** Chave que assina os tokens de incorporação (ADR-027, item 5); segredo, por variável de ambiente, 32 bytes ou mais. */
    public static final SettingKey<String> EMBED_SIGNING_KEY = register(new SettingKey<>("embed.signing-key",
            INSTALLATION, SettingType.TEXT, G_INSTALACAO, null, null, Set.of(), null, true));
    /** Validade do token de incorporação (ADR-027, item 5). */
    public static final SettingKey<Duration> EMBED_TOKEN_TTL = duration(INSTALLATION, G_INSTALACAO, "embed.token-ttl", "10m", "1m", null);
    /** Provedor OIDC do login da aplicação web do modo serviço (ADR-027, item 3). */
    public static final SettingKey<String> SERVER_OIDC_ISSUER = text(INSTALLATION, G_INSTALACAO, "server.oidc.issuer", null);
    /** Cliente público (sem segredo; PKCE) da aplicação web no provedor OIDC. */
    public static final SettingKey<String> SERVER_OIDC_CLIENT_ID = text(INSTALLATION, G_INSTALACAO, "server.oidc.client-id", null);
    public static final SettingKey<Integer> AUDIT_RETENTION_DAYS = integer(INSTALLATION, G_INSTALACAO,
            "audit.retention-days", 365, 1, null);
    public static final SettingKey<String> SETTINGS_PROVIDER = choice(INSTALLATION, G_INSTALACAO, "settings.provider",
            "table", "table", "custom");
    public static final SettingKey<Duration> SETTINGS_CACHE_TTL = duration(INSTALLATION, G_INSTALACAO,
            "settings.cache-ttl", "30s", "0s", null);
    public static final SettingKey<String> SECRETS_CIPHER = choice(INSTALLATION, G_INSTALACAO, "secrets.cipher",
            "aes-gcm", "aes-gcm", "custom");
    /** Chave mestra do {@code SecretCipher} padrão. Sem padrão; vem de variável de ambiente; nunca sai do servidor. */
    public static final SettingKey<String> SECRETS_MASTER_KEY = register(new SettingKey<>("secrets.master-key",
            INSTALLATION, SettingType.TEXT, G_INSTALACAO, null, null, Set.of(), null, true));
    public static final SettingKey<Integer> DATA_POOL_MAX_SIZE = integer(INSTALLATION, G_INSTALACAO,
            "data.pool.max-size", 5, 1, null);
    public static final SettingKey<Duration> DATA_POOL_IDLE_TIMEOUT = duration(INSTALLATION, G_INSTALACAO,
            "data.pool.idle-timeout", "5m", "1s", null);
    public static final SettingKey<Integer> DATA_MAX_LIST_SIZE = integer(INSTALLATION, G_INSTALACAO,
            "data.max-list-size", 1000, 1, null);

    // Envio agendado e desenho no servidor (ADR-031)

    /** Se o envio agendado existe na instalação; desligado por padrão. */
    public static final SettingKey<Boolean> SCHEDULE_AVAILABLE = bool(INSTALLATION, G_INSTALACAO, "schedule.available", false);
    public static final SettingKey<Duration> SCHEDULE_POLL_INTERVAL = duration(INSTALLATION, G_INSTALACAO,
            "schedule.poll-interval", "1m", "10s", null);
    public static final SettingKey<Integer> SCHEDULE_HISTORY_DAYS = integer(INSTALLATION, G_INSTALACAO,
            "schedule.history-days", 180, 1, null);
    /** Caminho do Chromium da implementação padrão do {@code DashboardRenderer}. */
    public static final SettingKey<String> RENDER_CHROMIUM_PATH = text(INSTALLATION, G_INSTALACAO, "render.chromium-path", null);
    /** Rota do hospedeiro com o {@code DashboardSnapshot}, chamada pelo Chromium da instalação. */
    public static final SettingKey<String> RENDER_PAGE_URL = text(INSTALLATION, G_INSTALACAO, "render.page-url", null);
    /** Tempo máximo de um desenho; também a validade do tíquete de desenho. */
    public static final SettingKey<Duration> RENDER_TIMEOUT = duration(INSTALLATION, G_INSTALACAO, "render.timeout", "60s",
            "5s", null);
    public static final SettingKey<Integer> RENDER_MAX_CONCURRENT = integer(INSTALLATION, G_INSTALACAO,
            "render.max-concurrent", 2, 1, null);

    // ---------------------------------------------------------------------------------------------
    // Tenant, dados (RFC-005, seção 3)

    public static final SettingKey<String> DATASETS_AUTHORING = choice(TENANT, G_DADOS, "datasets.authoring", "platform",
            "platform", "tenant-admin");
    public static final SettingKey<List<String>> DATASETS_ALLOWED_TYPES = list(TENANT, G_DADOS, "datasets.allowed-types",
            List.of("sql", "http", "provider", "static", "stream"), Set.of("sql", "http", "provider", "static", "stream"));
    public static final SettingKey<Integer> DATA_MAX_ROWS = integer(TENANT, G_DADOS, "data.max-rows", 5000, 1,
            new Limit(DATA_MAX_ROWS_CEILING.key(), Limit.Kind.CEILING));
    public static final SettingKey<Duration> DATA_TIMEOUT = duration(TENANT, G_DADOS, "data.timeout", "15s", "1s",
            new Limit(DATA_TIMEOUT_CEILING.key(), Limit.Kind.CEILING));
    public static final SettingKey<Duration> DATA_MIN_REFRESH = duration(TENANT, G_DADOS, "data.min-refresh", "30s", "1s",
            new Limit(DATA_MIN_REFRESH_FLOOR.key(), Limit.Kind.FLOOR));
    public static final SettingKey<Duration> DATA_DEFAULT_CACHE_TTL = duration(TENANT, G_DADOS, "data.default-cache-ttl",
            "5m", "0s", null);
    public static final SettingKey<Boolean> DATA_REQUIRE_READONLY_USER = bool(TENANT, G_DADOS,
            "data.require-readonly-user", true);
    public static final SettingKey<List<String>> HTTP_ALLOWED_HOSTS = list(TENANT, G_DADOS, "http.allowed-hosts",
            List.of(), Set.of());
    public static final SettingKey<Integer> STREAM_MAX_SUBSCRIPTIONS = integer(TENANT, G_DADOS,
            "stream.max-subscriptions", 20, 1, null);
    public static final SettingKey<Integer> STREAM_MAX_MESSAGES_PER_SECOND = integer(TENANT, G_DADOS,
            "stream.max-messages-per-second", 10, 1, null);

    // Tenant, editor e layout

    public static final SettingKey<List<String>> LAYOUT_MODES_ENABLED = list(TENANT, G_EDITOR, "layout.modes-enabled",
            List.of("grid", "canvas"), Set.of("grid", "canvas"));
    public static final SettingKey<Integer> LAYOUT_GRID_COLUMNS = integer(TENANT, G_EDITOR, "layout.grid.columns", 24, 1, null);
    public static final SettingKey<Integer> LAYOUT_GRID_ROW_HEIGHT = integer(TENANT, G_EDITOR, "layout.grid.row-height", 16, 1, null);
    public static final SettingKey<Integer> LAYOUT_GRID_GAP = integer(TENANT, G_EDITOR, "layout.grid.gap", 8, 0, null);
    public static final SettingKey<Map<String, Integer>> LAYOUT_GRID_BREAKPOINTS = register(new SettingKey<>(
            "layout.grid.breakpoints", TENANT, SettingType.INTEGER_MAP, G_EDITOR,
            orderedMap("lg", 1200, "md", 996, "sm", 768, "xs", 480), 0, Set.of(), null, false));
    public static final SettingKey<List<String>> LAYOUT_CANVAS_PRESETS = list(TENANT, G_EDITOR, "layout.canvas.presets",
            List.of("1920x1080", "3840x2160", "1080x1920"), Set.of());
    public static final SettingKey<Integer> LAYOUT_CANVAS_SNAP = integer(TENANT, G_EDITOR, "layout.canvas.snap", 8, 0, null);
    public static final SettingKey<Integer> EDITOR_UNDO_STEPS = integer(TENANT, G_EDITOR, "editor.undo-steps", 100, 100, null);
    public static final SettingKey<Duration> EDITOR_AUTOSAVE = duration(TENANT, G_EDITOR, "editor.autosave", "5s", "1s", null);
    public static final SettingKey<List<String>> WIDGETS_ENABLED_TYPES = list(TENANT, G_EDITOR, "widgets.enabled-types",
            List.of("*"), Set.of());
    public static final SettingKey<List<String>> WIDGETS_IFRAME_ALLOWED_ORIGINS = list(TENANT, G_EDITOR,
            "widgets.iframe-allowed-origins", List.of(), Set.of());
    /** Origens que podem incorporar os painéis do tenant em iframe ({@code frame-ancestors}, ADR-027, item 5). */
    public static final SettingKey<List<String>> EMBED_ALLOWED_ORIGINS = list(TENANT, G_PUBLICACAO, "embed.allowed-origins",
            List.of(), Set.of());
    public static final SettingKey<String> THEME_DEFAULT_SCHEME = choice(TENANT, G_EDITOR, "theme.default-scheme", "inherit",
            "light", "dark", "inherit");
    /** "Paleta padrão" na RFC-005; o identificador {@code default} é o do esquema do painel. */
    public static final SettingKey<List<String>> THEME_PALETTES = list(TENANT, G_EDITOR, "theme.palettes",
            List.of("default"), Set.of());
    /** "UF e municípios do Brasil" na RFC-005 [inferência: identificadores dos recortes, fixados pelo pacote 2]. */
    public static final SettingKey<List<String>> MAPS_GEOJSON = list(TENANT, G_EDITOR, "maps.geojson",
            List.of("br-uf", "br-municipios"), Set.of());

    // Tenant, interações e IA

    public static final SettingKey<Boolean> BLUEPRINT_ENABLED = bool(TENANT, G_INTERACOES, "blueprint.enabled", true);
    public static final SettingKey<Integer> BLUEPRINT_MAX_STEPS = integer(TENANT, G_INTERACOES, "blueprint.max-steps", 200, 1, null);
    public static final SettingKey<Integer> BLUEPRINT_MAX_EXPRESSION_DEPTH = integer(TENANT, G_INTERACOES,
            "blueprint.max-expression-depth", 32, 1, null);
    /** Operações por avaliação de expressão (ADR-008, adendo). */
    public static final SettingKey<Integer> BLUEPRINT_MAX_EXPRESSION_OPS = integer(TENANT, G_INTERACOES,
            "blueprint.max-expression-ops", 10_000, 1, null);
    /** Tamanho de lista criada ou percorrida por uma expressão (ADR-008, adendo). */
    public static final SettingKey<Integer> BLUEPRINT_MAX_LIST_SIZE = integer(TENANT, G_INTERACOES,
            "blueprint.max-list-size", 1000, 1, null);
    public static final SettingKey<List<String>> BLUEPRINT_NAVIGATE_ROUTES = list(TENANT, G_INTERACOES,
            "blueprint.navigate-routes", List.of(), Set.of());
    public static final SettingKey<Boolean> ASSISTANT_ENABLED = bool(TENANT, G_INTERACOES, "assistant.enabled", true);
    /** "O da instalação" na RFC-005: sem padrão no catálogo; a instalação define por {@code tenant-defaults}. */
    public static final SettingKey<String> ASSISTANT_PROVIDER = text(TENANT, G_INTERACOES, "assistant.provider", null);
    public static final SettingKey<String> ASSISTANT_MODEL = text(TENANT, G_INTERACOES, "assistant.model", null);
    /** Conexão {@code llm} do tenant com a chave do provedor; vazio usa {@code assistant.api-key} (ADR-026, adendo). */
    public static final SettingKey<String> ASSISTANT_CONNECTION = text(TENANT, G_INTERACOES, "assistant.connection", null);
    public static final SettingKey<Integer> ASSISTANT_MAX_TOKENS_PER_MESSAGE = integer(TENANT, G_INTERACOES,
            "assistant.max-tokens-per-message", 20000, 1, null);
    public static final SettingKey<Integer> ASSISTANT_MAX_TOOL_CALLS = integer(TENANT, G_INTERACOES,
            "assistant.max-tool-calls", 12, 1, null);
    public static final SettingKey<Boolean> ASSISTANT_SEND_DATA_SAMPLES = bool(TENANT, G_INTERACOES,
            "assistant.send-data-samples", false);
    /** Linhas de amostra por dataset; acima do teto da prévia de dataset (20), vale o teto (ADR-009, adendo). */
    public static final SettingKey<Integer> ASSISTANT_MAX_SAMPLE_ROWS = integer(TENANT, G_INTERACOES,
            "assistant.max-sample-rows", 5, 1, null);

    // Tenant, publicação, pacotes e app

    public static final SettingKey<Boolean> PUBLISH_SELF_PUBLISH = bool(TENANT, G_PUBLICACAO, "publish.self-publish", false);
    public static final SettingKey<List<String>> PUBLISH_SLOTS = list(TENANT, G_PUBLICACAO, "publish.slots", List.of(), Set.of());
    public static final SettingKey<Integer> DISPLAY_TOKEN_MAX_DAYS = integer(TENANT, G_PUBLICACAO,
            "display.token-max-days", 90, 1, null);
    public static final SettingKey<Boolean> EXPORT_IMAGE_ENABLED = bool(TENANT, G_PUBLICACAO, "export.image.enabled", true);
    public static final SettingKey<Boolean> TEMPLATES_PRODUCT_ENABLED = bool(TENANT, G_PUBLICACAO,
            "templates.product-enabled", true);
    public static final SettingKey<Boolean> PACKAGES_IMPORT_ENABLED = bool(TENANT, G_PUBLICACAO,
            "packages.import-enabled", true);
    public static final SettingKey<Boolean> PACKAGES_EXPORT_ENABLED = bool(TENANT, G_PUBLICACAO,
            "packages.export-enabled", true);
    public static final SettingKey<String> MOBILE_UNSUPPORTED_WIDGET = choice(TENANT, G_PUBLICACAO,
            "mobile.unsupported-widget", "notice", "notice", "hide", "webview");
    public static final SettingKey<Boolean> MOBILE_OFFLINE_CACHE = bool(TENANT, G_PUBLICACAO, "mobile.offline-cache", true);

    // Tenant, envio agendado (ADR-031)

    public static final SettingKey<Boolean> SCHEDULE_ENABLED = bool(TENANT, G_ENVIO, "schedule.enabled", false);
    /** Fuso IANA das horas das agendas; conferido por {@code ScheduleSettingsValidator}. */
    public static final SettingKey<String> SCHEDULE_TIMEZONE = text(TENANT, G_ENVIO, "schedule.timezone", "America/Sao_Paulo");
    public static final SettingKey<List<String>> SCHEDULE_FORMATS = list(TENANT, G_ENVIO, "schedule.formats",
            List.of("png", "pdf"), Set.of("png", "pdf"));
    /** Endereço para abrir o painel, com {@code {dashboardId}} e {@code {releaseId}}; vazio impede criar agenda. */
    public static final SettingKey<String> SCHEDULE_OPEN_URL = text(TENANT, G_ENVIO, "schedule.open-url", null);
    public static final SettingKey<Integer> SCHEDULE_MAX_PER_TENANT = integer(TENANT, G_ENVIO, "schedule.max-per-tenant", 20, 1, null);
    public static final SettingKey<Integer> SCHEDULE_MAX_RECIPIENTS = integer(TENANT, G_ENVIO, "schedule.max-recipients", 500, 1, null);
    /** Tentativas por ocorrência e por desenho; acima de {@link #SCHEDULE_MAX_ATTEMPTS_CAP}, vale o teto. */
    public static final SettingKey<Integer> SCHEDULE_MAX_ATTEMPTS = integer(TENANT, G_ENVIO, "schedule.max-attempts", 3, 1, null);
    /** Teto de {@code schedule.max-attempts} (RFC-005). */
    public static final int SCHEDULE_MAX_ATTEMPTS_CAP = 10;
    public static final SettingKey<Duration> SCHEDULE_RETRY_INTERVAL = duration(TENANT, G_ENVIO, "schedule.retry-interval",
            "10m", "1m", null);
    /** Largura do desenho de painel em grade; o painel em canvas usa o próprio tamanho. */
    public static final SettingKey<Integer> RENDER_VIEWPORT_WIDTH = integer(TENANT, G_ENVIO, "render.viewport-width", 1280, 320, null);

    /** Prefixo, dentro de {@code archboard.}, dos padrões de instalação para chaves de tenant (RFC-005, seção 3.1). */
    public static final String TENANT_DEFAULTS_PREFIX = "tenant-defaults.";

    private SettingsCatalog() {
    }

    /** Todas as chaves, na ordem da RFC-005. */
    public static List<SettingKey<?>> all() {
        return List.copyOf(BY_KEY.values());
    }

    public static Optional<SettingKey<?>> find(String key) {
        return Optional.ofNullable(BY_KEY.get(key));
    }

    // ---------------------------------------------------------------------------------------------

    private static <T> SettingKey<T> register(SettingKey<T> key) {
        if (BY_KEY.putIfAbsent(key.key(), key) != null) {
            throw new IllegalStateException("chave repetida no catálogo: " + key.key());
        }
        return key;
    }

    private static SettingKey<String> text(SettingLevel level, String group, String key, String def) {
        return register(new SettingKey<>(key, level, SettingType.TEXT, group, def, null, Set.of(), null, false));
    }

    private static SettingKey<String> choice(SettingLevel level, String group, String key, String def, String... allowed) {
        return register(new SettingKey<>(key, level, SettingType.ENUM, group, def, null, Set.of(allowed), null, false));
    }

    private static SettingKey<Boolean> bool(SettingLevel level, String group, String key, boolean def) {
        return register(new SettingKey<>(key, level, SettingType.BOOLEAN, group, def, null, Set.of(), null, false));
    }

    private static SettingKey<Integer> integer(SettingLevel level, String group, String key, int def, int min, Limit limit) {
        return register(new SettingKey<>(key, level, SettingType.INTEGER, group, def, min, Set.of(), limit, false));
    }

    private static SettingKey<Duration> duration(SettingLevel level, String group, String key, String def, String min,
                                                 Limit limit) {
        return register(new SettingKey<>(key, level, SettingType.DURATION, group, Durations.parse(def),
                Durations.parse(min), Set.of(), limit, false));
    }

    private static SettingKey<ByteSize> size(SettingLevel level, String group, String key, String def) {
        return register(new SettingKey<>(key, level, SettingType.SIZE, group, ByteSize.parse(def), new ByteSize(1),
                Set.of(), null, false));
    }

    private static SettingKey<List<String>> list(SettingLevel level, String group, String key, List<String> def,
                                                 Set<String> allowed) {
        return register(new SettingKey<>(key, level, SettingType.LIST, group, List.copyOf(def), null, allowed, null, false));
    }

    private static Map<String, Integer> orderedMap(Object... kv) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], (Integer) kv[i + 1]);
        }
        return java.util.Collections.unmodifiableMap(m);
    }
}
