package tech.integrall.archboard.core.painel;

import java.util.List;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.modelo.Dashboard;

/**
 * Regra conferida antes de publicar (RFC-004, seção 3: "Validação antes de publicar"). Devolve as
 * violações; vazia, a publicação segue.
 */
@FunctionalInterface
public interface PublicationRule {

    List<Violation> check(Scope scope, Dashboard dashboard, List<String> datasets);
}
