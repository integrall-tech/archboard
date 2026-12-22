package tech.integrall.archboard.core.agenda;

/**
 * Canal de entrega do hospedeiro, como e-mail ou mensagem (ADR-031, item 7). Exceção conta como falha, com o código
 * {@code schedule.channel.failed}.
 */
public interface DeliveryChannel {

    /** Chave estável gravada na agenda, como {@code email}. */
    String key();

    /** Nome mostrado no formulário da agenda. */
    String name();

    DeliveryResult deliver(Delivery delivery);
}
