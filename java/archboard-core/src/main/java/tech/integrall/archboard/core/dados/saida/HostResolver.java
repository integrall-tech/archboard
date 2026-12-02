package tech.integrall.archboard.core.dados.saida;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;

/** Resolve um host nos endereços dele. O padrão usa o DNS do JDK; os testes trocam por um fixo. */
@FunctionalInterface
public interface HostResolver {

    List<InetAddress> resolve(String host) throws UnknownHostException;

    HostResolver SYSTEM = host -> List.of(InetAddress.getAllByName(host));
}
