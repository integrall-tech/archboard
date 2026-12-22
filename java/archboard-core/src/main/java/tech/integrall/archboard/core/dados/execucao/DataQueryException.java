package tech.integrall.archboard.core.dados.execucao;

import java.util.Map;
import tech.integrall.archboard.core.erro.ArchBoardException;

/** Chamada de dados recusada ou que falhou. O código diz qual; a camada REST escolhe o status. */
public class DataQueryException extends ArchBoardException {

    /** Corpo da chamada inválido: nem painel nem publicação, ou os dois. 400. */
    public static final String REQUEST_INVALID = "data.request.invalid";
    /** Widget não existe no painel ou na publicação. 404. */
    public static final String WIDGET_NOT_FOUND = "data.widget.not-found";
    /** O widget não usa o dataset pedido. 403. */
    public static final String DATASET_NOT_REFERENCED = "data.dataset.not-referenced";
    /** Dataset inexistente no tenant, na plataforma e nos providers. 404. */
    public static final String DATASET_NOT_FOUND = "data.dataset.not-found";
    /** Parâmetro reservado no corpo: {@code tenantId}, {@code userId}, {@code scope.*}. 400. */
    public static final String PARAM_RESERVED = "data.param.reserved";
    /** Parâmetro que o dataset não declara. 400. */
    public static final String PARAM_UNKNOWN = "data.param.unknown";
    /** Parâmetro obrigatório ausente. 400. */
    public static final String PARAM_REQUIRED = "data.param.required";
    /** Parâmetro com valor do tipo errado. 400. */
    public static final String PARAM_INVALID = "data.param.invalid";
    /** Valor fora das opções declaradas do parâmetro (spec data-access, "Opções de parâmetro"). */
    public static final String PARAM_INVALID_OPTION = "data.param.invalid-option";
    /** Usuário sem o atributo de escopo e sem papel que o dispense. 403. */
    public static final String SCOPE_ATTRIBUTE_MISSING = "data.scope.attribute-missing";
    /** Lista de escopo maior que {@code archboard.data.max-list-size}. 400. */
    public static final String SCOPE_LIST_TOO_LARGE = "data.scope.list-too-large";
    /** Conexão do dataset não encontrada no tenant. 502. */
    public static final String CONNECTION_NOT_FOUND = "data.connection.not-found";
    /** Consulta passou do limite de tempo. 504. */
    public static final String TIMEOUT = "data.query.timeout";
    /** A fonte de dados recusou ou falhou. 502. Nunca carrega o texto da consulta nem a mensagem do banco. */
    public static final String FAILED = "data.query.failed";

    public DataQueryException(String code, Map<String, Object> params) {
        super(code, params);
    }
}
