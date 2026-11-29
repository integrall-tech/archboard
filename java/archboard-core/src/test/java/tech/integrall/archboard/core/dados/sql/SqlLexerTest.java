package tech.integrall.archboard.core.dados.sql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static tech.integrall.archboard.core.dados.sql.SqlDialect.ANSI;
import static tech.integrall.archboard.core.dados.sql.SqlDialect.POSTGRESQL;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Analisador léxico do SQL de dataset (ADR-016; spec data-access, "Dataset SQL restrito"; tarefa 7.6:
 * comentários, literais, dollar-quoting e tentativas de escape).
 */
class SqlLexerTest {

    private static void aceita(String sql, SqlDialect d) {
        SqlLexer.parse(sql, d);
    }

    private static void recusa(String sql, SqlDialect d, String codigo) {
        assertThatThrownBy(() -> SqlLexer.parse(sql, d))
                .isInstanceOfSatisfying(SqlRejectedException.class, e -> assertThat(e.code()).isEqualTo(codigo));
    }

    // ---------------------------------------------------------------------------------------------
    // Instrução única e de leitura

    @ParameterizedTest
    @ValueSource(strings = {
            "select 1",
            "SELECT * FROM pedido",
            "  \n\t select 1",
            "with t as (select 1) select * from t",
            "(select 1) union (select 2)",
            "-- comentário\nselect 1",
            "/* comentário */ select 1",
    })
    void aceitaUmaInstrucaoDeLeitura(String sql) {
        aceita(sql, POSTGRESQL);
        aceita(sql, ANSI);
    }

    // Cenário: Segunda instrução.
    @ParameterizedTest
    @ValueSource(strings = {
            "select 1; select 2",
            "select 1; drop table pedido",
            "select 1;",
            "select 1 ;\n",
    })
    void recusaSegundaInstrucaoEPontoEVirgulaFinal(String sql) {
        recusa(sql, POSTGRESQL, SqlRejectedException.MULTIPLE_STATEMENTS);
        recusa(sql, ANSI, SqlRejectedException.MULTIPLE_STATEMENTS);
    }

    // Cenário: Instrução que não é leitura.
    @ParameterizedTest
    @ValueSource(strings = {
            "insert into pedido values (1)",
            "update pedido set valor = 0",
            "delete from pedido",
            "drop table pedido",
            "truncate pedido",
            "copy pedido to '/tmp/x'",
            "call apagar_tudo()",
            "set role postgres",
            "-- select\ndelete from pedido",
            "/* select */ delete from pedido",
            "'select' ",
    })
    void recusaQuemNaoComecaPorSelectOuWith(String sql) {
        recusa(sql, POSTGRESQL, SqlRejectedException.NOT_A_QUERY);
    }

    @Test
    void recusaTextoVazio() {
        recusa("", POSTGRESQL, SqlRejectedException.EMPTY);
        recusa("   ", POSTGRESQL, SqlRejectedException.EMPTY);
        recusa("-- só comentário", POSTGRESQL, SqlRejectedException.EMPTY);
    }

    // ---------------------------------------------------------------------------------------------
    // Ponto e vírgula escondido: dentro de literal, identificador, comentário ou dollar-quoting

    // Cenário: Ponto e vírgula dentro de literal ou comentário.
    @ParameterizedTest
    @ValueSource(strings = {
            "select 'a;b'",
            "select 'it''s; ok'",
            "select \"coluna;estranha\" from t",
            "select \"aspas \"\" dobradas;\" from t",
            "select 1 -- ; comentário de linha",
            "select 1 /* ; comentário de bloco */",
            "select 1 /* várias\n linhas ; */ from t",
    })
    void pontoEVirgulaEscondidoEmAmbosOsDialetos(String sql) {
        aceita(sql, POSTGRESQL);
        aceita(sql, ANSI);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select $$a;b$$",
            "select $corpo$ texto; com $$ dentro $corpo$",
            "select E'barra \\' e ; dentro'",
            "select 1 /* externo /* interno ; */ ainda ; */",
    })
    void pontoEVirgulaEscondidoNoPostgres(String sql) {
        aceita(sql, POSTGRESQL);
    }

    // ---------------------------------------------------------------------------------------------
    // Tentativas de escape

    @Test
    void comentarioDeLinhaTerminaNaQuebraDeLinha() {
        recusa("select 1 -- comentário\n; drop table pedido", POSTGRESQL, SqlRejectedException.MULTIPLE_STATEMENTS);
    }

    @Test
    void comentarioDentroDeLiteralNaoEsconde() {
        recusa("select '--' ; drop table pedido", POSTGRESQL, SqlRejectedException.MULTIPLE_STATEMENTS);
        recusa("select '/*' ; drop table pedido -- */", POSTGRESQL, SqlRejectedException.MULTIPLE_STATEMENTS);
    }

    @Test
    void barraInvertidaSoEscapaEmLiteralE() {
        // Em literal comum do PostgreSQL, \ não escapa: o literal termina em \' e o ; fica de fora.
        recusa("select 'a\\'; drop table pedido; --'", POSTGRESQL, SqlRejectedException.MULTIPLE_STATEMENTS);
        // No ANSI não existe E'...': a barra não escapa e o ; aparece.
        recusa("select E'a\\'; drop table pedido --'", ANSI, SqlRejectedException.MULTIPLE_STATEMENTS);
    }

    @Test
    void comentarioAninhadoSoNoPostgres() {
        String sql = "select 1 /* a /* b */ ; */";
        aceita(sql, POSTGRESQL);
        recusa(sql, ANSI, SqlRejectedException.MULTIPLE_STATEMENTS);
    }

    @Test
    void dollarQuotingSoNoPostgres() {
        recusa("select $$a;b$$", ANSI, SqlRejectedException.MULTIPLE_STATEMENTS);
    }

    @Test
    void marcaDeDollarQuotingPrecisaFecharIgual() {
        recusa("select $a$ texto ; $b$", POSTGRESQL, SqlRejectedException.UNTERMINATED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"select 'aberto", "select \"aberto", "select 1 /* aberto", "select $$ aberto"})
    void literalOuComentarioSemFimERecusado(String sql) {
        recusa(sql, POSTGRESQL, SqlRejectedException.UNTERMINATED);
    }

    @Test
    void escritaDentroDeWithPassaPeloAnalisadorEFicaParaATransacao() {
        // O analisador não é a barreira (ADR-016, item 7): isto passa aqui e falha na transação
        // somente leitura, coberta pelo teste de execução contra o PostgreSQL.
        aceita("with apagados as (delete from pedido returning *) select count(*) from apagados", POSTGRESQL);
    }

    // ---------------------------------------------------------------------------------------------
    // Parâmetros nomeados

    @Test
    void extraiParametrosNaOrdemComCaminho() {
        ParsedSql p = SqlLexer.parse("select * from pedido where tenant_id = :tenantId"
                + " and data between :periodo.inicio and :periodo.fim"
                + " and (:filial is null or filial = :filial)"
                + " and (:scope.vendedorId is null or vendedor_id = :scope.vendedorId)", POSTGRESQL);

        assertThat(p.parameterNames()).containsExactly("tenantId", "periodo.inicio", "periodo.fim", "filial",
                "scope.vendedorId");
        assertThat(p.parameters()).hasSize(7);
        assertThat(p.parameters().get(1).root()).isEqualTo("periodo");
        assertThat(p.references("tenantId")).isTrue();
    }

    @Test
    void ignoraCastELiteraisEComentarios() {
        ParsedSql p = SqlLexer.parse("select :valor::numeric, ':falso', \":ident\", $$ :dollar $$"
                + " -- :linha\n /* :bloco */ from t where x = :real", POSTGRESQL);

        assertThat(p.parameterNames()).containsExactly("valor", "real");
    }

    @Test
    void posicoesPermitemReescreverOTexto() {
        String sql = "select * from t where a = :a and b = :b";
        ParsedSql p = SqlLexer.parse(sql, POSTGRESQL);

        assertThat(sql.substring(p.parameters().get(0).start(), p.parameters().get(0).end())).isEqualTo(":a");
        assertThat(sql.substring(p.parameters().get(1).start(), p.parameters().get(1).end())).isEqualTo(":b");
    }

    @Test
    void dialetoPeloNomeDoProduto() {
        assertThat(SqlDialect.fromProductName("PostgreSQL")).isEqualTo(POSTGRESQL);
        assertThat(SqlDialect.fromProductName("Oracle")).isEqualTo(ANSI);
        assertThat(SqlDialect.fromProductName(null)).isEqualTo(ANSI);
    }
}
