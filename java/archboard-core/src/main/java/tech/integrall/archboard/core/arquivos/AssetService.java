package tech.integrall.archboard.core.arquivos;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditEventTypes;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.erro.NotFoundException;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.permissao.Action;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.ResourceRef;
import tech.integrall.archboard.core.permissao.ResourceType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Repositório de arquivos do tenant (add-templates-packages-server, A.1; RFC-003, seção 4). Quem edita painéis envia
 * e apaga; quem vê publicações ou edita painéis lê, porque o widget {@code image} precisa do arquivo no visualizador.
 * O tipo é conferido pelo conteúdo ({@link AssetTypes}), e o tamanho, por {@code assets.max-size}.
 */
public final class AssetService {

    private static final String RESOURCE = "asset";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    /** Tipo do widget que mostra arquivos do repositório (RFC-003, seção 4.1). */
    public static final String IMAGE_WIDGET = "image";
    /** Caracteres do nome mostrado. */
    public static final int MAX_NAME = 200;

    private final AssetStore store;
    private final PermissionEvaluator permissions;
    private final TenantSettings settings;
    private final AuditSink audit;
    private final Clock clock;

    public AssetService(AssetStore store, PermissionEvaluator permissions, TenantSettings settings, AuditSink audit, Clock clock) {
        this.store = Objects.requireNonNull(store, "store");
        this.permissions = Objects.requireNonNull(permissions, "permissions");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Grava um arquivo.
     *
     * @param name nome original, só para mostrar
     * @throws AssetException tipo não aceito, acima do tamanho ou vazio
     */
    public StoredAsset upload(Scope scope, String name, byte[] content) {
        requireEdit(scope);
        if (content == null || content.length == 0 || name == null || name.isBlank()) {
            throw new AssetException(AssetException.INVALID, Map.of());
        }
        long max = settings.get(scope.tenantId(), SettingsCatalog.ASSETS_MAX_SIZE).bytes();
        if (content.length > max) {
            throw new AssetException(AssetException.TOO_LARGE, Map.of("limit", max, "setting", SettingsCatalog.ASSETS_MAX_SIZE.key()));
        }
        String type = AssetTypes.detect(content).orElseThrow(() ->
                new AssetException(AssetException.TYPE_NOT_ALLOWED, Map.of("allowed", List.copyOf(AssetTypes.ALLOWED))));
        String shown = name.strip();
        // Só o nome, sem caminho, e com tamanho limitado: nunca vira caminho de arquivo.
        shown = shown.substring(Math.max(shown.lastIndexOf('/'), shown.lastIndexOf('\\')) + 1);
        if (shown.length() > MAX_NAME) {
            shown = shown.substring(0, MAX_NAME);
        }
        StoredAsset asset = new StoredAsset(UUID.randomUUID().toString(), shown.isEmpty() ? "arquivo" : shown, type,
                content.length, sha256(content), clock.instant(), scope.userId());
        store.save(scope.tenantId(), asset, content.clone());
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("name", asset.name());
        details.put("mediaType", type);
        details.put("size", asset.size());
        details.put("sha256", asset.sha256());
        record(scope, AuditEventTypes.ASSET_UPLOADED, asset.id(), details);
        return asset;
    }

    /**
     * Grava um arquivo lido de um fluxo, sem ler mais que {@code assets.max-size} mais um byte: um corpo grande demais
     * é recusado sem ir inteiro para a memória.
     */
    public StoredAsset upload(Scope scope, String name, InputStream in) {
        requireEdit(scope);
        long max = settings.get(scope.tenantId(), SettingsCatalog.ASSETS_MAX_SIZE).bytes();
        byte[] content;
        try {
            content = in.readNBytes((int) Math.min(Integer.MAX_VALUE - 8, max + 1));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return upload(scope, name, content);
    }

    public List<StoredAsset> list(Scope scope) {
        requireView(scope);
        return store.list(scope.tenantId());
    }

    public StoredAsset info(Scope scope, String id) {
        requireView(scope);
        return store.find(scope.tenantId(), id).orElseThrow(() -> new NotFoundException(RESOURCE, id));
    }

    /** O conteúdo, para servir ao navegador. */
    public byte[] content(Scope scope, String id) {
        requireView(scope);
        return store.content(scope.tenantId(), id).orElseThrow(() -> new NotFoundException(RESOURCE, id));
    }

    /**
     * O conteúdo para o telão por link (ADR-024): o escopo do link não tem papéis, então a regra é outra. Só sai o
     * arquivo que algum widget {@code image} da publicação do link referencia; o token não abre o repositório.
     *
     * @param documentJson documento da publicação do link
     */
    public StoredAsset infoForDisplay(Scope scope, String documentJson, String id) {
        if (!referencedImages(documentJson).contains(id)) {
            throw new NotFoundException(RESOURCE, id);
        }
        return store.find(scope.tenantId(), id).orElseThrow(() -> new NotFoundException(RESOURCE, id));
    }

    /** Conteúdo de {@link #infoForDisplay}. */
    public byte[] contentForDisplay(Scope scope, String documentJson, String id) {
        infoForDisplay(scope, documentJson, id);
        return store.content(scope.tenantId(), id).orElseThrow(() -> new NotFoundException(RESOURCE, id));
    }

    /** Ids de arquivo que os widgets {@code image} do documento referenciam ({@code props.asset}). */
    public static java.util.Set<String> referencedImages(String documentJson) {
        java.util.Set<String> ids = new java.util.LinkedHashSet<>();
        JsonNode widgets = JSON.readTree(documentJson).path("widgets");
        for (JsonNode w : widgets) {
            JsonNode asset = w.path("props").path("asset");
            if (IMAGE_WIDGET.equals(w.path("type").asString(null)) && asset.isString()) {
                ids.add(asset.asString());
            }
        }
        return ids;
    }

    public void delete(Scope scope, String id) {
        requireEdit(scope);
        if (!store.delete(scope.tenantId(), id)) {
            throw new NotFoundException(RESOURCE, id);
        }
        record(scope, AuditEventTypes.ASSET_DELETED, id, Map.of());
    }

    // ---------------------------------------------------------------------------------------------

    private void requireEdit(Scope scope) {
        if (!permissions.can(scope, Action.EDIT, ResourceRef.collection(ResourceType.DASHBOARD))) {
            throw new PermissionDeniedException(Action.EDIT.name(), ResourceType.DASHBOARD.name());
        }
    }

    private void requireView(Scope scope) {
        if (!permissions.can(scope, Action.VIEW, ResourceRef.collection(ResourceType.RELEASE))
                && !permissions.can(scope, Action.VIEW, ResourceRef.collection(ResourceType.DASHBOARD))) {
            throw new PermissionDeniedException(Action.VIEW.name(), ResourceType.RELEASE.name());
        }
    }

    private void record(Scope scope, String type, String id, Map<String, Object> details) {
        audit.record(new AuditEvent(type, scope.tenantId(), scope.userId(), clock.instant(), RESOURCE, id, details));
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
