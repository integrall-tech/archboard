package tech.integrall.archboard.core.dados.catalogo;

import java.util.Map;
import tech.integrall.archboard.core.erro.ArchBoardException;

/** Gravação de dataset recusada por regra de catálogo. */
public class DatasetCatalogException extends ArchBoardException {

    /** Chave já usada por dataset da plataforma ou por provider. 409. */
    public static final String KEY_TAKEN = "dataset.key.taken";
    /** Tipo fora de {@code datasets.allowed-types} do tenant. 403. */
    public static final String TYPE_NOT_ALLOWED = "dataset.type.not-allowed";
    /** Conexão inexistente no tenant. 400. */
    public static final String CONNECTION_UNKNOWN = "dataset.connection.unknown";
    /** A conexão do dataset é de um tipo que não serve a dataset (a {@code llm}, do assistente). */
    public static final String CONNECTION_KIND = "dataset.connection.kind";

    public DatasetCatalogException(String code, Map<String, Object> params) {
        super(code, params);
    }
}
