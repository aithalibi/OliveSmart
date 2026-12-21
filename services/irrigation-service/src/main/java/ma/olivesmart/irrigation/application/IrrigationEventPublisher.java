package ma.olivesmart.irrigation.application;

import java.util.UUID;

import ma.olivesmart.common.messaging.event.DomainEvent;
import ma.olivesmart.common.messaging.event.Events;
import ma.olivesmart.common.messaging.event.MessagingTopology;
import ma.olivesmart.irrigation.domain.IrrigationAppliqueeEntity;
import ma.olivesmart.irrigation.domain.Recommandation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/**
 * Publication des evenements du domaine irrigation.
 *
 * <p>Une panne du courtier ne doit pas invalider une recommandation deja
 * calculee et persistee : les erreurs de publication sont journalisees, pas
 * propagees.</p>
 */
@Component
public class IrrigationEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(IrrigationEventPublisher.class);

    static final String ROUTING_GENERATED = "irrigation.recommendation.generated";
    static final String ROUTING_DECIDED = "irrigation.recommendation.decided";
    static final String ROUTING_APPLIED = "irrigation.applied";
    static final String ROUTING_AWAITING = "irrigation.recommendation.awaiting-validation";
    static final String ROUTING_PROBE_STALE = "sensor.probe.stale";

    private final RabbitTemplate rabbitTemplate;

    public IrrigationEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    /** Publie {@code irrigation.recommendation.generated}. */
    public void recommendationGenerated(Recommandation r, String correlationId) {
        Events.IrrigationRecommendationGenerated payload = new Events.IrrigationRecommendationGenerated(
                r.getParcelId(), r.getId(), r.getStatut().name(), r.getDoseMm(), r.getModeleCode(),
                r.getVersionModele(), r.getModeCalcul().name());
        send(ROUTING_GENERATED, MessagingTopology.IRRIGATION_EXCHANGE, r.getParcelId(), payload,
                correlationId);
    }

    /** Publie {@code irrigation.recommendation.awaiting-validation}. */
    public void recommendationAwaitingValidation(Recommandation r, UUID agronomistId,
                                                 String correlationId) {
        Events.RecommendationAwaitingValidation payload = new Events.RecommendationAwaitingValidation(
                r.getParcelId(), r.getId(), agronomistId, r.getDoseMm());
        send(ROUTING_AWAITING, MessagingTopology.IRRIGATION_EXCHANGE, r.getParcelId(), payload,
                correlationId);
    }

    /** Publie {@code irrigation.recommendation.decided}. */
    public void recommendationDecided(Recommandation r, String correlationId) {
        Events.IrrigationRecommendationDecided payload = new Events.IrrigationRecommendationDecided(
                r.getParcelId(), r.getId(), r.getAgronomeId(), r.getStatut().name(),
                r.getDoseValideeMm(), r.getCommentaireDecision());
        send(ROUTING_DECIDED, MessagingTopology.IRRIGATION_EXCHANGE, r.getParcelId(), payload,
                correlationId);
    }

    /** Publie {@code irrigation.applied}. */
    public void irrigationApplied(IrrigationAppliqueeEntity application, String correlationId) {
        Events.IrrigationApplied payload = new Events.IrrigationApplied(
                application.getParcelId(), application.getRecommandationId(), application.getDebut(),
                application.getDureeMin(), application.getDebitM3h(), application.getVolumeM3(),
                application.getMmEquivalent());
        send(ROUTING_APPLIED, MessagingTopology.IRRIGATION_EXCHANGE, application.getParcelId(),
                payload, correlationId);
    }

    /** Publie {@code sensor.probe.stale} lorsqu'une sonde est perimee. */
    public void probeStale(UUID parcelId, UUID sensorId, long ageDays, String correlationId) {
        Events.ProbeStale payload = new Events.ProbeStale(parcelId, sensorId, ageDays);
        send(ROUTING_PROBE_STALE, MessagingTopology.SENSOR_EXCHANGE, parcelId, payload, correlationId);
    }

    private void send(String routingKey, String exchange, UUID parcelId, Object payload,
                      String correlationId) {
        try {
            DomainEvent<Object> event = DomainEvent.of(routingKey, parcelId, correlationId, payload);
            rabbitTemplate.convertAndSend(exchange, routingKey, event);
        } catch (RuntimeException e) {
            log.warn("Publication de {} impossible (parcelle {}) : {}", routingKey, parcelId, e.toString());
        }
    }
}
