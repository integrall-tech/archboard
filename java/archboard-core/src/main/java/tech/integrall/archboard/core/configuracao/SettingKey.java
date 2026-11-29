package tech.integrall.archboard.core.configuracao;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Uma entrada do catálogo de parâmetros (ADR-015, item 5): chave estável, tipo, padrão, faixa e nível.
 *
 * @param key          chave, sem o prefixo {@code archboard.}
 * @param level        nível
 * @param type         tipo do valor
 * @param group        grupo da tela de parâmetros, como na RFC-005 ({@code dados}, {@code editor}, ...)
 * @param defaultValue padrão do catálogo; {@code null} quando não há padrão
 * @param min          mínimo para inteiro, duração e tamanho, ou {@code null}
 * @param allowed      valores permitidos para {@link SettingType#ENUM} e itens de {@link SettingType#LIST}
 * @param limit        limite da instalação, para chaves de tenant que o têm
 * @param secret       valor nunca sai do servidor: não aparece em API nem em log
 * @param <T>          tipo Java do valor
 */
public record SettingKey<T>(String key, SettingLevel level, SettingType type, String group, T defaultValue,
                            Comparable<?> min, Set<String> allowed, Limit limit, boolean secret) {

    public SettingKey {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(group, "group");
        allowed = allowed == null ? Set.of() : Set.copyOf(allowed);
    }

    public Optional<Limit> limitOpt() {
        return Optional.ofNullable(limit);
    }
}
