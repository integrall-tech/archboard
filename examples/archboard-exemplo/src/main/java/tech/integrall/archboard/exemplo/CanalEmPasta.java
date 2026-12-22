package tech.integrall.archboard.exemplo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tech.integrall.archboard.core.agenda.Delivery;
import tech.integrall.archboard.core.agenda.DeliveryChannel;
import tech.integrall.archboard.core.agenda.DeliveryResult;

/**
 * Canal de entrega que grava o arquivo numa pasta, SÓ PARA O EXEMPLO (ADR-031; add-scheduled-delivery, tarefa 8.1).
 * Um produto de verdade manda e-mail ou mensagem pelo próprio serviço, resolvendo o endereço pelo identificador do
 * usuário. Aqui, cada destinatário ganha uma cópia em {@code <pasta>/<tenant>/<usuário>/<arquivo>}, com o link de
 * abertura ao lado, para conferir o que cada um recebeu.
 *
 * <p>Pasta pela propriedade {@code exemplo.envios.pasta} (padrão {@code target/envios}). Exceção conta como falha do
 * canal, com o código {@code schedule.channel.failed}.
 */
@Component
public class CanalEmPasta implements DeliveryChannel {

    private static final Logger LOG = LoggerFactory.getLogger(CanalEmPasta.class);

    private final Path pasta;

    public CanalEmPasta(@Value("${exemplo.envios.pasta:target/envios}") String pasta) {
        this.pasta = Path.of(pasta);
    }

    @Override
    public String key() {
        return "pasta";
    }

    @Override
    public String name() {
        return "Pasta local (exemplo)";
    }

    @Override
    public DeliveryResult deliver(Delivery delivery) {
        try {
            for (String usuario : delivery.recipients()) {
                Path destino = pasta.resolve(seguro(delivery.tenantId())).resolve(seguro(usuario));
                Files.createDirectories(destino);
                Files.write(destino.resolve(seguro(delivery.fileName())), delivery.file().bytes());
                Files.writeString(destino.resolve(seguro(delivery.fileName()) + ".link.txt"),
                        delivery.title() + System.lineSeparator() + (delivery.link() == null ? "" : delivery.link()));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        LOG.info("Envio gravado na pasta: {}", delivery);
        return DeliveryResult.sent(delivery.recipients().size());
    }

    /** Nome de arquivo sem separador de pasta nem "..". */
    private static String seguro(String nome) {
        return nome.replaceAll("[^A-Za-z0-9._-]", "_").replaceAll("^\\.+", "_");
    }
}
