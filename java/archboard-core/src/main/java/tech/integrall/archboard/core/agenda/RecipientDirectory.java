package tech.integrall.archboard.core.agenda;

import java.util.List;

/**
 * Grupos de destinatários do tenant, implementados pelo hospedeiro (ADR-031, item 2). O ArchBoard guarda só o
 * identificador do grupo; os membros são lidos no momento de cada envio.
 */
public interface RecipientDirectory {

    /** Grupos que podem receber envios no tenant, para o formulário da agenda. */
    List<RecipientGroup> groups(String tenantId);

    /**
     * Identificadores dos usuários do grupo no momento do envio. Grupo desconhecido devolve lista vazia.
     */
    List<String> members(String tenantId, String groupId);
}
