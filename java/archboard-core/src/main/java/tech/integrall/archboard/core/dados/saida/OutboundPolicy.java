package tech.integrall.archboard.core.dados.saida;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettings;

/**
 * Política das chamadas de saída do servidor (ADR-025, item 4), a mesma para HTTP, WebSocket e MQTT: o host
 * precisa estar em {@code http.allowed-hosts} do tenant e, com {@code security.block-private-hosts} ligado,
 * todo endereço resolvido precisa ser público. Conferida ao gravar a conexão e antes de cada conexão de saída.
 *
 * <p>Na lista, {@code api.exemplo.com} vale só para esse host; {@code *.exemplo.com} vale para os subdomínios,
 * não para {@code exemplo.com}. A comparação ignora maiúsculas e o ponto final.
 */
public final class OutboundPolicy {

    private final TenantSettings settings;
    private final HostResolver resolver;

    public OutboundPolicy(TenantSettings settings, HostResolver resolver) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.resolver = Objects.requireNonNull(resolver, "resolver");
    }

    /** Confere o host da URL para o tenant e devolve os endereços resolvidos. */
    public List<InetAddress> check(String tenantId, URI uri) {
        String host = uri.getHost();
        if (host == null || host.isBlank() || uri.getUserInfo() != null) {
            throw new OutboundException(OutboundException.INVALID_URL, Map.of());
        }
        String normalizado = normalizar(host);
        List<String> permitidos = settings.get(tenantId, SettingsCatalog.HTTP_ALLOWED_HOSTS);
        if (permitidos.stream().noneMatch(p -> permite(normalizar(p), normalizado))) {
            throw new OutboundException(OutboundException.HOST_NOT_ALLOWED, Map.of("host", normalizado));
        }
        List<InetAddress> enderecos;
        try {
            enderecos = resolver.resolve(normalizado);
        } catch (UnknownHostException e) {
            throw new OutboundException(OutboundException.UNRESOLVED, Map.of("host", normalizado));
        }
        if (enderecos.isEmpty()) {
            throw new OutboundException(OutboundException.UNRESOLVED, Map.of("host", normalizado));
        }
        if (settings.get(tenantId, SettingsCatalog.SECURITY_BLOCK_PRIVATE_HOSTS)
                && enderecos.stream().anyMatch(OutboundPolicy::naoPublico)) {
            throw new OutboundException(OutboundException.PRIVATE_ADDRESS, Map.of("host", normalizado));
        }
        return enderecos;
    }

    private static String normalizar(String host) {
        String h = host.trim().toLowerCase(Locale.ROOT);
        if (h.startsWith("[") && h.endsWith("]")) {
            h = h.substring(1, h.length() - 1);
        }
        return h.endsWith(".") ? h.substring(0, h.length() - 1) : h;
    }

    static boolean permite(String padrao, String host) {
        if (padrao.startsWith("*.")) {
            String sufixo = padrao.substring(1);
            return host.endsWith(sufixo) && host.length() > sufixo.length();
        }
        return padrao.equals(host);
    }

    /**
     * Endereço que não é público: não especificado, loopback, link-local (inclui os de metadados de nuvem, como
     * 169.254.169.254), privado, CGNAT (inclui 100.100.100.200), multicast, reservado e os equivalentes IPv6,
     * inclusive o IPv4 embutido em IPv6.
     */
    public static boolean naoPublico(InetAddress a) {
        if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress()
                || a.isMulticastAddress()) {
            return true;
        }
        byte[] b = a.getAddress();
        if (a instanceof Inet4Address) {
            return ipv4NaoPublico(b);
        }
        if (a instanceof Inet6Address) {
            int b0 = b[0] & 0xff;
            // fc00::/7 (local único) e fec0::/10 (site-local antigo).
            if ((b0 & 0xfe) == 0xfc || (b0 == 0xfe && (b[1] & 0xc0) == 0xc0)) {
                return true;
            }
            // ::ffff:a.b.c.d (IPv4 mapeado), ::a.b.c.d (compatível) e 64:ff9b::/96 (NAT64): vale o IPv4.
            boolean zeros10 = true;
            for (int i = 0; i < 10; i++) {
                zeros10 &= b[i] == 0;
            }
            boolean mapeado = zeros10 && ((b[10] == (byte) 0xff && b[11] == (byte) 0xff) || (b[10] == 0 && b[11] == 0));
            boolean nat64 = b0 == 0x00 && (b[1] & 0xff) == 0x64 && (b[2] & 0xff) == 0xff && (b[3] & 0xff) == 0x9b;
            if (mapeado || nat64) {
                return ipv4NaoPublico(new byte[] {b[12], b[13], b[14], b[15]});
            }
            // 2001:db8::/32 (documentação).
            return b0 == 0x20 && b[1] == 0x01 && (b[2] & 0xff) == 0x0d && (b[3] & 0xff) == 0xb8;
        }
        return true;
    }

    private static boolean ipv4NaoPublico(byte[] b) {
        int o0 = b[0] & 0xff;
        int o1 = b[1] & 0xff;
        int o2 = b[2] & 0xff;
        return o0 == 0                                  // 0.0.0.0/8
                || o0 == 10                             // 10/8
                || o0 == 127                            // loopback
                || (o0 == 100 && (o1 & 0xc0) == 64)     // 100.64/10, CGNAT
                || (o0 == 169 && o1 == 254)             // link-local e metadados
                || (o0 == 172 && (o1 & 0xf0) == 16)     // 172.16/12
                || (o0 == 192 && o1 == 0 && (o2 == 0 || o2 == 2))  // 192.0.0/24 e 192.0.2/24
                || (o0 == 192 && o1 == 168)             // 192.168/16
                || (o0 == 198 && (o1 & 0xfe) == 18)     // 198.18/15
                || (o0 == 198 && o1 == 51 && o2 == 100) // 198.51.100/24
                || (o0 == 203 && o1 == 0 && o2 == 113)  // 203.0.113/24
                || o0 >= 224;                           // multicast, reservado e broadcast
    }
}
