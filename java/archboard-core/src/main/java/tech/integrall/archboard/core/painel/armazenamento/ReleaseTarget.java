package tech.integrall.archboard.core.painel.armazenamento;

/**
 * Um destinatário de uma publicação (RFC-004, seção 3): combina um {@code slot} do hospedeiro com um
 * papel ou um usuário. Campo nulo vale para qualquer valor: {@code (slot "home.vendedor", role
 * "VENDEDOR", user null)} alcança todo vendedor no slot; {@code (null, null, "u42")} alcança o usuário
 * {@code u42} em qualquer slot.
 *
 * @param slot   local de exibição do hospedeiro, ou {@code null}
 * @param role   papel, ou {@code null}
 * @param userId usuário, ou {@code null}
 */
public record ReleaseTarget(String slot, String role, String userId) {

    /**
     * Se este destino alcança o usuário.
     *
     * @param slotAsked slot consultado, ou {@code null} para qualquer slot
     */
    public boolean matches(String slotAsked, String user, java.util.Set<String> roles) {
        boolean slotOk = slot == null || slotAsked == null || slot.equals(slotAsked);
        boolean roleOk = role == null || roles.contains(role);
        boolean userOk = userId == null || userId.equals(user);
        return slotOk && roleOk && userOk;
    }
}
