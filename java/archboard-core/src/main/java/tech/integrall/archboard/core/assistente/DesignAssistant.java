package tech.integrall.archboard.core.assistente;

/**
 * O agente de IA do designer (ADR-009). O núcleo chama o assistente só por esta interface: o hospedeiro pode
 * registrar a própria implementação, sobre o runtime de agentes dele, e o modo serviço usa a do módulo
 * {@code archboard-assistant} (ADR-026).
 *
 * <p>Regras que toda implementação segue, conferidas pela suíte de contrato:
 * <ul>
 *   <li>o painel só muda pelas ferramentas: o assistente propõe com {@link AssistantTools#proposePatch} e mostra
 *       com {@link AssistantTools#renderDraft}; não há ferramenta para aplicar, e quem aplica é o autor;</li>
 *   <li>o texto da resposta vai por {@link AssistantEvent.Text}; os eventos {@code tool}, {@code draft},
 *       {@code question}, {@code done} e {@code error} quem emite é o núcleo;</li>
 *   <li>os tokens usados são informados a cada chamada ao modelo por {@link AssistantTools#reportTokens}; quando o
 *       orçamento acaba, as ferramentas lançam {@link AssistantBudgetExceededException}, que a implementação deixa
 *       passar;</li>
 *   <li>com {@link AssistantRequest#cancelled()} verdadeiro, a implementação para o quanto antes.</li>
 * </ul>
 */
public interface DesignAssistant {

    /**
     * Responde a uma mensagem do autor. Bloqueia até terminar.
     *
     * @param request a mensagem, o histórico da sessão e o modelo escolhido
     * @param tools   as ferramentas do agente, já presas à sessão, ao usuário e ao painel
     * @param events  por onde sai o texto da resposta
     */
    void respond(AssistantRequest request, AssistantTools tools, AssistantEventSink events);

    /**
     * Versão do prompt de sistema (por exemplo, o hash do arquivo), registrada na auditoria de cada rascunho para
     * saber qual prompt gerou qual proposta (ADR-026, item 6). Sem prompt próprio, {@code null}.
     */
    default String promptVersion() {
        return null;
    }
}
