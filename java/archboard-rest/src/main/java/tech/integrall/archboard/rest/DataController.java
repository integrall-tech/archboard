package tech.integrall.archboard.rest;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tech.integrall.archboard.core.dados.DataRequest;
import tech.integrall.archboard.core.dados.DataResponse;
import tech.integrall.archboard.core.dados.DataService;
import tech.integrall.archboard.core.escopo.Scope;
import tools.jackson.databind.JsonNode;

/**
 * {@code POST /data}: a chamada única de dados (RFC-002, seção 4; tarefa 4.6). O corpo só tem chave de
 * dataset e parâmetros; o escopo vem do servidor.
 */
@ArchBoardApi
@RestController
@RequestMapping("/data")
public class DataController {

    private final DataService data;

    public DataController(DataService data) {
        this.data = data;
    }

    @PostMapping
    public DataResponse query(Scope scope, @RequestBody JsonNode body) {
        return data.query(scope, new DataRequest(text(body, "releaseId"), text(body, "dashboardId"),
                text(body, "widgetId"), text(body, "dataset"), body.get("params")));
    }

    private static String text(JsonNode body, String field) {
        JsonNode n = body.get(field);
        return n != null && n.isString() ? n.asString() : null;
    }
}
