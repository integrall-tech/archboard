package tech.integrall.archboard.starter;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Parâmetros de instalação, prefixo {@code archboard.} (RFC-005, seção 2). Nesta etapa só o schema; o
 * catálogo completo, com faixas e tetos, entra com o grupo 5 do add-core-foundation e passa a ser a
 * única porta de leitura.
 */
@ConfigurationProperties(prefix = "archboard")
public class ArchBoardProperties {

    /** Schema do banco do ArchBoard. Chave {@code schema} do catálogo; padrão {@code archboard}. */
    private String schema = "archboard";

    public String getSchema() {
        return schema;
    }

    public void setSchema(String schema) {
        this.schema = schema;
    }
}
