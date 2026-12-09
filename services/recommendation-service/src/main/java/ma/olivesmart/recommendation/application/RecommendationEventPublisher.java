package ma.olivesmart.recommendation.application;

import java.util.List;
import java.util.UUID;

import ma.olivesmart.common.messaging.event.DomainEvent;
import ma.olivesmart.common.messaging.event.Events;
import ma.olivesmart.common.messaging.event.MessagingTopology;
import ma.olivesmart.recommendation.domain.Recommendation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/**
 * Publication des evenements du domaine recommandation (E10-E12).
 *
 * <p>Une panne du courtier ne doit pas invalider une recommandation deja
 * calculee et persistee : les erreurs de publication sont journalisees, pas
 * propagees.</p>
 */
@Component
public class RecommendationEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(RecommendationEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public RecommendationEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    /**
     * Publie RecommendationIssued sur l'echange recommendation.
     *
     * @param recommendation recommandation emise
     * @param correlationId  identifiant de correlation de la requete
     */
    public void recommendationIssued(Recommendation recommendation, String correlationId) {
        Events.RecommendationIssued payload = new Events.RecommendationIssued(
                recommendation.getParcelId(),
                recommendation.getId(),
                recommendation.getHorizonDays(),
                recommendation.getDoseMm(),
                recommendation.getModelCode(),
                recommendation.getModelVersion(),
                recommendation.getReliability().name());
        send("recommendation.issued", recommendation.getParcelId(), payload, correlationId);
    }

    /**
     * Publie DoseCapped lorsqu'au moins un garde-fou a modifie la dose.
     *
     * @param recommendation recommandation emise
     * @param correlationId  identifiant de correlation
     */
    public void doseCapped(Recommendation recommendation, String correlationId) {
        List<String> flags = recommendation.getFlags();
        if (flags.isEmpty()) {
            return;
        }
        Events.DoseCapped payload = new Events.DoseCapped(
                recommendation.getParcelId(),
                recommendation.getId(),
                recommendation.getRawDoseMm(),
                recommendation.getDoseMm(),
                flags);
        send("dose.capped", recommendation.getParcelId(), payload, correlationId);
    }

    private void send(String routingKey, UUID parcelId, Object payload, String correlationId) {
        try {
            DomainEvent<Object> event = DomainEvent.of(routingKey, parcelId, correlationId, payload);
            rabbitTemplate.convertAndSend(MessagingTopology.RECOMMENDATION_EXCHANGE, routingKey, event);
        } catch (RuntimeException e) {
            log.warn("Publication de {} impossible (parcelle {}) : {}", routingKey, parcelId, e.toString());
        }
    }
}
