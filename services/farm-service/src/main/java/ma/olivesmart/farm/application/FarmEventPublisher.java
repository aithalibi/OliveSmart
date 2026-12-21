package ma.olivesmart.farm.application;

import ma.olivesmart.common.messaging.event.DomainEvent;
import ma.olivesmart.common.messaging.event.Events;
import ma.olivesmart.common.messaging.event.MessagingTopology;
import ma.olivesmart.farm.domain.Parcel;
import ma.olivesmart.farm.domain.ProfilAgronomique;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/**
 * Publication de {@code farm.parcel.changed} sur l'echange {@code farm.events}.
 *
 * <p>Une panne du courtier ne doit pas invalider une ecriture deja validee :
 * les erreurs sont journalisees, jamais propagees.</p>
 */
@Component
public class FarmEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(FarmEventPublisher.class);

    static final String ROUTING_PARCEL_CHANGED = "farm.parcel.changed";

    private final RabbitTemplate rabbitTemplate;

    public FarmEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    /** Cree, modification ou archivage d'une parcelle ; l'etat publie est l'etat courant. */
    public void parcelChanged(Parcel parcel, ProfilAgronomique profile, String changeType,
                              String correlationId) {
        Events.FarmParcelChanged payload = new Events.FarmParcelChanged(
                parcel.getId(),
                parcel.getFarmId(),
                changeType,
                parcel.getLatitude(),
                parcel.getLongitude(),
                parcel.getAltitudeM(),
                profile == null ? null : profile.getTawMm(),
                profile == null ? null : profile.getKc());
        DomainEvent<Events.FarmParcelChanged> event =
                DomainEvent.of("ParcelChanged", parcel.getId(), correlationId, payload);
        try {
            rabbitTemplate.convertAndSend(MessagingTopology.FARM_EXCHANGE, ROUTING_PARCEL_CHANGED, event);
        } catch (RuntimeException e) {
            log.warn("Publication de {} impossible (parcelle {}) : {}",
                    ROUTING_PARCEL_CHANGED, parcel.getId(), e.toString());
        }
    }
}
