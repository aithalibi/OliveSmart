package ma.olivesmart.alert.infrastructure;

import ma.olivesmart.alert.domain.Alert;
import ma.olivesmart.common.messaging.event.DomainEvent;
import ma.olivesmart.common.messaging.event.Events;
import ma.olivesmart.common.messaging.event.MessagingTopology;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/**
 * Publication des evenements d'alerte sur l'echange topic {@code alert.events}.
 *
 * <p>Les messages sont enveloppes dans un {@link DomainEvent} pour porter
 * l'identifiant d'idempotence et la correlation utilises par les consommateurs.</p>
 */
@Component
public class AlertEventPublisher {

    static final String ROUTING_RAISED = "alert.raised";
    static final String ROUTING_ACKNOWLEDGED = "alert.acknowledged";

    private final RabbitTemplate rabbitTemplate;

    public AlertEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void alertRaised(Alert alert, String correlationId) {
        Events.AlertRaised payload = new Events.AlertRaised(
                alert.getParcelId(),
                alert.getId(),
                alert.getSeverity().name(),
                alert.getCode(),
                alert.getMessage());
        publish(ROUTING_RAISED, DomainEvent.of("AlertRaised", alert.getParcelId(), correlationId, payload));
    }

    public void alertAcknowledged(Alert alert, String correlationId) {
        Events.AlertAcknowledged payload = new Events.AlertAcknowledged(
                alert.getParcelId(),
                alert.getId(),
                alert.getAcknowledgedBy(),
                alert.getAcknowledgedAt());
        publish(ROUTING_ACKNOWLEDGED,
                DomainEvent.of("AlertAcknowledged", alert.getParcelId(), correlationId, payload));
    }

    private void publish(String routingKey, DomainEvent<?> event) {
        rabbitTemplate.convertAndSend(MessagingTopology.ALERT_EXCHANGE, routingKey, event);
    }
}
