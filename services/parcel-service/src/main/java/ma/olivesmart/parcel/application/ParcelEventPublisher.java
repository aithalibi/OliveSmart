package ma.olivesmart.parcel.application;

import ma.olivesmart.common.messaging.event.DomainEvent;
import ma.olivesmart.common.messaging.event.Events;
import ma.olivesmart.common.messaging.event.MessagingTopology;
import ma.olivesmart.parcel.domain.Parcel;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/**
 * Publication des evenements de parcelle sur l'echange topic {@code parcel.events}.
 *
 * <p>Les messages sont enveloppes dans un {@link DomainEvent} pour porter
 * l'identifiant d'idempotence et la correlation utilises par les consommateurs.</p>
 */
@Component
public class ParcelEventPublisher {

    static final String ROUTING_CREATED = "parcel.created";
    static final String ROUTING_UPDATED = "parcel.updated";
    static final String ROUTING_ARCHIVED = "parcel.archived";

    private final RabbitTemplate rabbitTemplate;

    public ParcelEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void parcelCreated(Parcel parcel, String correlationId) {
        Events.ParcelCreated payload = new Events.ParcelCreated(
                parcel.getId(), parcel.getOwnerId(), parcel.getName(), parcel.getAreaHa());
        publish(ROUTING_CREATED, DomainEvent.of("ParcelCreated", parcel.getId(), correlationId, payload));
    }

    public void parcelUpdated(Parcel parcel, String correlationId) {
        Events.ParcelUpdated payload = new Events.ParcelUpdated(
                parcel.getId(), parcel.getName(), parcel.getAreaHa());
        publish(ROUTING_UPDATED, DomainEvent.of("ParcelUpdated", parcel.getId(), correlationId, payload));
    }

    public void parcelArchived(Parcel parcel, String reason, String correlationId) {
        Events.ParcelArchived payload = new Events.ParcelArchived(parcel.getId(), reason);
        publish(ROUTING_ARCHIVED, DomainEvent.of("ParcelArchived", parcel.getId(), correlationId, payload));
    }

    private void publish(String routingKey, DomainEvent<?> event) {
        rabbitTemplate.convertAndSend(MessagingTopology.PARCEL_EXCHANGE, routingKey, event);
    }
}
