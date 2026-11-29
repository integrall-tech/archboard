package tech.integrall.archboard.core.erro;

import java.util.Map;

/** Recurso inexistente ou de outro tenant: as duas situações dão a mesma resposta, 404. */
public class NotFoundException extends ArchBoardException {

    public NotFoundException(String resourceType, String id) {
        super("resource.not-found", Map.of("type", resourceType, "id", id));
    }
}
