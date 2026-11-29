package tech.integrall.archboard.core.configuracao;

import java.util.List;

/**
 * Uma linha da tela de parâmetros (RFC-005, seção 6): o que a tela precisa para se gerar do catálogo.
 * Valores já na forma de exibição: duração e tamanho como texto, número como número.
 */
public record SettingView(String key, String group, SettingType type, Object defaultValue, Object minimum,
                          List<String> allowed, Object limit, String limitKey, Limit.Kind limitKind,
                          Object value, SettingOrigin origin) {
}
