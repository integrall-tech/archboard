package tech.integrall.archboard.core.painel.exibicao;

/** Link recém-criado e o token, que só aparece aqui (ADR-024, item 1). */
public record CreatedDisplayLink(DisplayLink link, String token) {
}
