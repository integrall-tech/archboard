package tech.integrall.archboard.core.dados.saida;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;

/** ADR-025, item 4: hosts permitidos e bloqueio de endereços privados e de metadados. */
class OutboundPolicyTest {

    private static InetAddress ip(String literal) {
        try {
            return InetAddress.getByName(literal);
        } catch (UnknownHostException e) {
            throw new IllegalStateException(e);
        }
    }

    /** DNS de teste: cada host resolve para os endereços dados; o resto não resolve. */
    private static HostResolver dns(Map<String, List<String>> tabela) {
        return host -> {
            List<String> ips = tabela.get(host);
            if (ips == null) {
                throw new UnknownHostException(host);
            }
            return ips.stream().map(OutboundPolicyTest::ip).toList();
        };
    }

    private static OutboundPolicy politica(boolean bloquear, HostResolver dns, String... permitidos) {
        InMemoryTenantSettingStore store = new InMemoryTenantSettingStore();
        Clock relogio = Clock.systemUTC();
        InstallationSettings inst = InstallationSettings.from(Map.of("settings.cache-ttl", "0s",
                "security.block-private-hosts", String.valueOf(bloquear)));
        store.save("t1", "http.allowed-hosts", "[" + String.join(",", java.util.Arrays.stream(permitidos)
                .map(p -> "\"" + p + "\"").toList()) + "]", "admin", relogio.instant());
        TenantSettings cfg = new TenantSettings(new DefaultSettingsProvider(store, inst, relogio), inst,
                new RolePermissionEvaluator(), new RecordingAuditSink(), relogio, List.of());
        return new OutboundPolicy(cfg, dns);
    }

    @Test
    void enderecosNaoPublicos() {
        for (String s : List.of("127.0.0.1", "10.1.2.3", "172.16.0.1", "172.31.255.255", "192.168.0.10", "169.254.169.254",
                "100.64.0.1", "100.100.100.200", "0.0.0.0", "224.0.0.1", "255.255.255.255", "198.18.0.1", "192.0.2.5",
                "::1", "::", "fe80::1", "fc00::1", "fd00:ec2::254", "::ffff:10.0.0.1", "::ffff:169.254.169.254",
                "64:ff9b::a9fe:a9fe", "2001:db8::1")) {
            assertThat(OutboundPolicy.naoPublico(ip(s))).as(s).isTrue();
        }
        for (String s : List.of("8.8.8.8", "172.32.0.1", "100.128.0.1", "200.160.2.3", "2001:4860:4860::8888", "::ffff:8.8.8.8")) {
            assertThat(OutboundPolicy.naoPublico(ip(s))).as(s).isFalse();
        }
    }

    // Cenário: Host permitido.
    @Test
    void hostDaListaComEnderecoPublico() {
        OutboundPolicy p = politica(true, dns(Map.of("api.exemplo.com", List.of("200.160.2.3"))), "api.exemplo.com");
        assertThat(p.check("t1", URI.create("https://API.exemplo.com./v1"))).hasSize(1);
    }

    @Test
    void hostForaDaListaOuCuringa() {
        HostResolver d = dns(Map.of("a.exemplo.com", List.of("200.160.2.3"), "exemplo.com", List.of("200.160.2.4")));
        OutboundPolicy p = politica(true, d, "*.exemplo.com");
        assertThat(p.check("t1", URI.create("https://a.exemplo.com"))).isNotEmpty();
        // O curinga não vale para o domínio sem subdomínio nem para sufixo parecido.
        assertThatThrownBy(() -> p.check("t1", URI.create("https://exemplo.com")))
                .hasFieldOrPropertyWithValue("code", OutboundException.HOST_NOT_ALLOWED);
        assertThatThrownBy(() -> p.check("t1", URI.create("https://maexemplo.com")))
                .hasFieldOrPropertyWithValue("code", OutboundException.HOST_NOT_ALLOWED);
        // Lista vazia em outro tenant: nada é permitido.
        assertThatThrownBy(() -> p.check("t2", URI.create("https://a.exemplo.com")))
                .hasFieldOrPropertyWithValue("code", OutboundException.HOST_NOT_ALLOWED);
    }

    // Cenário: Endereço privado — basta um dos endereços resolvidos ser privado.
    @Test
    void qualquerEnderecoPrivadoBloqueiaEDesligarLibera() {
        HostResolver d = dns(Map.of("misto.exemplo.com", List.of("200.160.2.3", "10.0.0.5"),
                "broker.interno", List.of("192.168.1.20")));
        OutboundPolicy bloqueando = politica(true, d, "misto.exemplo.com", "broker.interno");
        assertThatThrownBy(() -> bloqueando.check("t1", URI.create("https://misto.exemplo.com")))
                .hasFieldOrPropertyWithValue("code", OutboundException.PRIVATE_ADDRESS);
        assertThatThrownBy(() -> bloqueando.check("t1", URI.create("tcp://broker.interno:1883")))
                .hasFieldOrPropertyWithValue("code", OutboundException.PRIVATE_ADDRESS);
        // Instalação on-premises com o bloqueio desligado.
        OutboundPolicy liberada = politica(false, d, "broker.interno");
        assertThat(liberada.check("t1", URI.create("tcp://broker.interno:1883"))).hasSize(1);
    }

    @Test
    void urlComCredencialSemHostOuQueNaoResolve() {
        OutboundPolicy p = politica(true, dns(Map.of()), "api.exemplo.com");
        assertThatThrownBy(() -> p.check("t1", URI.create("https://u:s@api.exemplo.com")))
                .hasFieldOrPropertyWithValue("code", OutboundException.INVALID_URL);
        assertThatThrownBy(() -> p.check("t1", URI.create("file:///etc/passwd")))
                .hasFieldOrPropertyWithValue("code", OutboundException.INVALID_URL);
        assertThatThrownBy(() -> p.check("t1", URI.create("https://api.exemplo.com")))
                .hasFieldOrPropertyWithValue("code", OutboundException.UNRESOLVED);
    }
}
