package tech.integrall.archboard.starter;

/**
 * O hospedeiro não registrou um {@code ScopeResolver}. A aplicação não sobe: rodar sem escopo é a
 * falha que o ArchBoard existe para impedir (RFC-001, seção 3).
 */
public class MissingScopeResolverException extends IllegalStateException {

    public MissingScopeResolverException() {
        super("archboard.scope-resolver.missing");
    }
}
