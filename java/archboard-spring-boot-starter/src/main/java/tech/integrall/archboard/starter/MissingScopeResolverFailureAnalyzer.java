package tech.integrall.archboard.starter;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/** Explica a quem implanta por que a aplicação não subiu e o que fazer. Mensagem de operação, não de interface. */
class MissingScopeResolverFailureAnalyzer extends AbstractFailureAnalyzer<MissingScopeResolverException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, MissingScopeResolverException cause) {
        return new FailureAnalysis(
                "O ArchBoard precisa de um bean tech.integrall.archboard.core.escopo.ScopeResolver e nenhum foi"
                        + " registrado. Sem ele não há tenant nem usuário em cada requisição, e o ArchBoard não sobe"
                        + " sem escopo (RFC-001, seção 3).",
                "Registre um bean ScopeResolver que leia tenant, usuário, papéis e atributos da identidade do"
                        + " hospedeiro. Com Archbase, adicione o módulo archboard-archbase.",
                cause);
    }
}
