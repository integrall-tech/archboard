package tech.integrall.archboard.exemplo;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import tech.integrall.archboard.core.agenda.RecipientDirectory;
import tech.integrall.archboard.core.agenda.RecipientGroup;

/**
 * Grupos de destinatários do envio agendado, SÓ PARA O EXEMPLO (ADR-031; add-scheduled-delivery, tarefa 8.1). Um
 * produto de verdade lê os grupos do próprio cadastro (no VendaX, as revendas e os perfis). Os membros são lidos a
 * cada envio, e cada um recebe só o que o próprio escopo permite: no grupo da carteira v1, a Ana vê só a carteira
 * dela.
 */
@Component
public class GruposDoExemplo implements RecipientDirectory {

    private static final Map<String, List<Grupo>> GRUPOS = Map.of(
            "aurora", List.of(
                    new Grupo("carteira-v1", "Carteira v1", List.of("ana")),
                    new Grupo("carteira-v2", "Carteira v2", List.of("bruno")),
                    new Grupo("gestao", "Gestão", List.of("gil"))),
            "boreal", List.of(
                    new Grupo("carteira-v1", "Carteira v1", List.of("zeca")),
                    new Grupo("gestao", "Gestão", List.of("gina"))));

    private record Grupo(String id, String nome, List<String> membros) {
    }

    @Override
    public List<RecipientGroup> groups(String tenantId) {
        return GRUPOS.getOrDefault(tenantId, List.of()).stream().map(g -> new RecipientGroup(g.id(), g.nome())).toList();
    }

    @Override
    public List<String> members(String tenantId, String groupId) {
        return GRUPOS.getOrDefault(tenantId, List.of()).stream()
                .filter(g -> g.id().equals(groupId))
                .findFirst()
                .map(Grupo::membros)
                .orElse(List.of());
    }
}
