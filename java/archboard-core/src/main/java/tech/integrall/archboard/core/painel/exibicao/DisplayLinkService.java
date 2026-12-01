package tech.integrall.archboard.core.painel.exibicao;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditEventTypes;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.erro.NotFoundException;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.armazenamento.DashboardRelease;
import tech.integrall.archboard.core.painel.armazenamento.DashboardStore;
import tech.integrall.archboard.core.permissao.Action;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.ResourceRef;
import tech.integrall.archboard.core.permissao.ResourceType;

/**
 * Links de exibição de telão (ADR-024): criar, listar e revogar, por quem pode publicar o painel, e autenticar
 * o token de uma tela sem usuário. O token tem 256 bits aleatórios, aparece uma vez e só o hash é guardado.
 */
public final class DisplayLinkService {

    /** Prefixo do usuário sintético do link na auditoria e no escopo. */
    public static final String USER_PREFIX = "display:";
    static final String RESOURCE = "display-link";
    private static final int TOKEN_BYTES = 32;
    private static final int MAX_NAME = 100;

    private final DisplayLinkStore store;
    private final DashboardStore dashboards;
    private final PermissionEvaluator permissions;
    private final TenantSettings settings;
    private final AuditSink audit;
    private final Clock clock;
    private final SecureRandom random;

    public DisplayLinkService(DisplayLinkStore store, DashboardStore dashboards, PermissionEvaluator permissions,
                              TenantSettings settings, AuditSink audit, Clock clock) {
        this(store, dashboards, permissions, settings, audit, clock, new SecureRandom());
    }

    DisplayLinkService(DisplayLinkStore store, DashboardStore dashboards, PermissionEvaluator permissions,
                       TenantSettings settings, AuditSink audit, Clock clock, SecureRandom random) {
        this.store = Objects.requireNonNull(store, "store");
        this.dashboards = Objects.requireNonNull(dashboards, "dashboards");
        this.permissions = Objects.requireNonNull(permissions, "permissions");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.random = Objects.requireNonNull(random, "random");
    }

    /**
     * Cria um link para a publicação, com o escopo fixo e a validade em dias (de 1 a
     * {@code display.token-max-days}). Devolve o token, que não é guardado nem volta a aparecer.
     */
    public CreatedDisplayLink create(Scope scope, String dashboardId, String releaseId, String name,
                                     Map<String, Object> attributes, int validityDays) {
        requirePublish(scope, dashboardId);
        DashboardRelease release = releaseOf(scope.tenantId(), dashboardId, releaseId);
        int max = settings.get(scope.tenantId(), SettingsCatalog.DISPLAY_TOKEN_MAX_DAYS);
        if (validityDays < 1 || validityDays > max) {
            throw new DisplayLinkException(DisplayLinkException.VALIDITY, Map.of("max", max));
        }
        String cleanName = name == null ? "" : name.strip();
        if (cleanName.isEmpty() || cleanName.length() > MAX_NAME) {
            throw new DisplayLinkException(DisplayLinkException.REQUEST_INVALID, Map.of("field", "name"));
        }
        Map<String, Object> attrs = attributes == null ? Map.of() : attributes;
        for (Map.Entry<String, Object> e : attrs.entrySet()) {
            if (e.getKey() == null || e.getKey().isBlank() || !scalarOrList(e.getValue())) {
                throw new DisplayLinkException(DisplayLinkException.REQUEST_INVALID, Map.of("field", "attributes"));
            }
        }
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = clock.instant();
        DisplayLink link = store.save(new DisplayLink(UUID.randomUUID().toString(), scope.tenantId(), release.dashboardId(),
                release.id(), cleanName, hash(token), attrs, now.plus(Duration.ofDays(validityDays)), now, scope.userId(),
                null, null, null));
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("dashboardId", link.dashboardId());
        details.put("releaseId", link.releaseId());
        details.put("expiresAt", link.expiresAt().toString());
        details.put("attributes", link.attributes().keySet().stream().sorted().toList());
        audit.record(new AuditEvent(AuditEventTypes.DISPLAY_LINK_CREATED, scope.tenantId(), scope.userId(), now, RESOURCE,
                link.id(), details));
        return new CreatedDisplayLink(link, token);
    }

    /** Links da publicação, para quem pode publicar o painel (nunca com o token). */
    public List<DisplayLink> list(Scope scope, String dashboardId, String releaseId) {
        requirePublish(scope, dashboardId);
        releaseOf(scope.tenantId(), dashboardId, releaseId);
        return store.list(scope.tenantId(), releaseId);
    }

    /** Revoga: a próxima chamada com o token é recusada (ADR-024, item 5). */
    public DisplayLink revoke(Scope scope, String dashboardId, String releaseId, String linkId) {
        requirePublish(scope, dashboardId);
        DisplayLink link = store.find(scope.tenantId(), linkId)
                .filter(l -> l.releaseId().equals(releaseId) && dashboardId.equals(l.dashboardId()))
                .orElseThrow(() -> new NotFoundException(RESOURCE, linkId));
        if (link.revokedAt() != null) {
            return link;
        }
        Instant now = clock.instant();
        DisplayLink revoked = store.save(link.revoked(now, scope.userId()));
        audit.record(new AuditEvent(AuditEventTypes.DISPLAY_LINK_REVOKED, scope.tenantId(), scope.userId(), now, RESOURCE,
                link.id(), Map.of("releaseId", link.releaseId())));
        return revoked;
    }

    /**
     * Autentica o token de uma tela: devolve o link e o escopo fixo dele, ou recusa com
     * {@code display.link.invalid}, {@code display.link.revoked} ou {@code display.link.expired}. O primeiro uso
     * de cada dia (UTC) gera evento de auditoria.
     */
    public DisplaySession authenticate(String token) {
        if (token == null || token.isBlank() || token.length() > 200) {
            throw new DisplayLinkException(DisplayLinkException.INVALID, Map.of());
        }
        DisplayLink link = store.findByTokenHash(hash(token.strip()))
                .orElseThrow(() -> new DisplayLinkException(DisplayLinkException.INVALID, Map.of()));
        Instant now = clock.instant();
        switch (link.status(now)) {
            case REVOKED -> throw new DisplayLinkException(DisplayLinkException.REVOKED, Map.of());
            case EXPIRED -> throw new DisplayLinkException(DisplayLinkException.EXPIRED, Map.of());
            default -> { }
        }
        boolean firstToday = link.lastUsedAt() == null
                || !link.lastUsedAt().atZone(ZoneOffset.UTC).toLocalDate().equals(now.atZone(ZoneOffset.UTC).toLocalDate());
        if (firstToday) {
            link = store.save(link.used(now));
            audit.record(new AuditEvent(AuditEventTypes.DISPLAY_LINK_USED, link.tenantId(), USER_PREFIX + link.id(), now,
                    RESOURCE, link.id(), Map.of("releaseId", link.releaseId())));
        }
        Scope scope = new Scope(link.tenantId(), USER_PREFIX + link.id(), Set.of(), link.attributes());
        return new DisplaySession(link, scope);
    }

    /** A publicação do link, lida no tenant dele. */
    public DashboardRelease release(DisplaySession session) {
        DisplayLink link = session.link();
        return dashboards.release(link.tenantId(), link.releaseId())
                .orElseThrow(() -> new DisplayLinkException(DisplayLinkException.INVALID, Map.of()));
    }

    /** SHA-256 do token, em hexadecimal: é o que o banco guarda. */
    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }

    private void requirePublish(Scope scope, String dashboardId) {
        if (!permissions.can(scope, Action.PUBLISH, ResourceRef.of(ResourceType.DASHBOARD, dashboardId))) {
            throw new PermissionDeniedException(Action.PUBLISH.name(), ResourceType.DASHBOARD.name());
        }
    }

    private DashboardRelease releaseOf(String tenantId, String dashboardId, String releaseId) {
        return dashboards.release(tenantId, releaseId)
                .filter(r -> r.dashboardId().equals(dashboardId))
                .orElseThrow(() -> new NotFoundException("release", releaseId));
    }

    private static boolean scalarOrList(Object v) {
        if (v instanceof String || v instanceof Number || v instanceof Boolean) {
            return true;
        }
        if (v instanceof List<?> l) {
            return l.stream().allMatch(x -> x instanceof String || x instanceof Number);
        }
        return false;
    }
}
