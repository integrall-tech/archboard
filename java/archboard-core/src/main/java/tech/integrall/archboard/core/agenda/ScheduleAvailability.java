package tech.integrall.archboard.core.agenda;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettings;

/**
 * Se o envio agendado existe (spec scheduled-delivery, "Disponibilidade do envio agendado"): {@code schedule.available}
 * ligado na instalação, {@code schedule.enabled} ligado no tenant, e as quatro interfaces presentes:
 * {@link RecipientDirectory}, {@link UserScopeResolver}, ao menos um {@link DeliveryChannel} e um
 * {@link DashboardRenderer}.
 */
public final class ScheduleAvailability {

    private final TenantSettings settings;
    private final RecipientDirectory directory;
    private final UserScopeResolver users;
    private final List<DeliveryChannel> channels;
    private final DashboardRenderer renderer;

    /** Interfaces ausentes chegam como {@code null} ou lista vazia. */
    public ScheduleAvailability(TenantSettings settings, RecipientDirectory directory, UserScopeResolver users,
                                List<DeliveryChannel> channels, DashboardRenderer renderer) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.directory = directory;
        this.users = users;
        this.channels = channels == null ? List.of() : List.copyOf(channels);
        this.renderer = renderer;
    }

    /** A instalação tem a função: parâmetro ligado e todas as interfaces. */
    public boolean installed() {
        return settings.installation().get(SettingsCatalog.SCHEDULE_AVAILABLE) && directory != null && users != null
                && !channels.isEmpty() && renderer != null;
    }

    /** A função está disponível no tenant. */
    public boolean available(String tenantId) {
        return installed() && settings.get(tenantId, SettingsCatalog.SCHEDULE_ENABLED);
    }

    public Optional<RecipientDirectory> directory() {
        return Optional.ofNullable(directory);
    }

    public Optional<UserScopeResolver> users() {
        return Optional.ofNullable(users);
    }

    public List<DeliveryChannel> channels() {
        return channels;
    }

    public Optional<DeliveryChannel> channel(String key) {
        return channels.stream().filter(c -> c.key().equals(key)).findFirst();
    }

    public Optional<DashboardRenderer> renderer() {
        return Optional.ofNullable(renderer);
    }
}
