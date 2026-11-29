package tech.integrall.archboard.core.configuracao;

/** Quem precisa reagir a parâmetro alterado, como um cache de outro módulo. */
@FunctionalInterface
public interface SettingChangeListener {

    void changed(SettingChange change);
}
