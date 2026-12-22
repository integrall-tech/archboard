package tech.integrall.archboard.exemplo;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tech.integrall.archboard.core.agenda.Delivery;
import tech.integrall.archboard.core.agenda.DeliveryResult;
import tech.integrall.archboard.core.agenda.RecipientGroup;
import tech.integrall.archboard.core.agenda.RenderedFile;

/** As interfaces do envio agendado no hospedeiro de exemplo (ADR-031; add-scheduled-delivery, tarefa 8.1). */
class AgendaDoExemploTest {

    @Test
    void gruposPorTenantComMembrosLidosNoEnvio() {
        GruposDoExemplo grupos = new GruposDoExemplo();
        assertEquals(List.of(new RecipientGroup("carteira-v1", "Carteira v1"), new RecipientGroup("carteira-v2", "Carteira v2"),
                new RecipientGroup("gestao", "Gestão")), grupos.groups("aurora"));
        assertEquals(List.of("ana"), grupos.members("aurora", "carteira-v1"));
        assertEquals(List.of("zeca"), grupos.members("boreal", "carteira-v1"));
        assertEquals(List.of(), grupos.members("aurora", "desconhecido"));
        assertEquals(List.of(), grupos.groups("outro"));
    }

    @Test
    void escopoDoUsuarioIgualAoDoTokenEDoProprioTenant() {
        TokensFixosScopeResolver escopos = new TokensFixosScopeResolver();
        assertEquals(Map.of("vendedorId", "v1"), escopos.resolve("aurora", "ana").orElseThrow().attributes());
        assertEquals(Map.of("vendedorId", "v2"), escopos.resolve("aurora", "bruno").orElseThrow().attributes());
        // A Ana não existe no outro tenant.
        assertTrue(escopos.resolve("boreal", "ana").isEmpty());
        assertTrue(escopos.resolve("aurora", "ninguem").isEmpty());
    }

    @Test
    void canalGravaUmaCopiaPorDestinatarioComOLink(@TempDir Path pasta) throws Exception {
        CanalEmPasta canal = new CanalEmPasta(pasta.toString());
        byte[] png = {(byte) 0x89, 'P', 'N', 'G'};
        Delivery d = new Delivery("aurora", "ag1", Instant.parse("2026-12-22T10:00:00Z"), 1, List.of("ana", "../fora"), Map.of(),
                "Vendas do mês", "http://localhost/#/publicacao/d1", new RenderedFile(png, "image/png"), "vendas-do-mes-2026-12-22.png",
                "schedule.delivery.message");
        DeliveryResult r = canal.deliver(d);
        assertEquals(DeliveryResult.sent(2), r);
        assertArrayEquals(png, Files.readAllBytes(pasta.resolve("aurora/ana/vendas-do-mes-2026-12-22.png")));
        assertTrue(Files.readString(pasta.resolve("aurora/ana/vendas-do-mes-2026-12-22.png.link.txt")).contains("/#/publicacao/d1"));
        // Identificador com separador não sai da pasta.
        assertTrue(Files.exists(pasta.resolve("aurora/__fora/vendas-do-mes-2026-12-22.png")));
    }
}
