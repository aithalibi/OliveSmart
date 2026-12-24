package ma.olivesmart.common.messaging;

import ma.olivesmart.common.messaging.event.IrrigationApplicationEvent;
import ma.olivesmart.common.messaging.event.RecommendationDecisionEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Publication des evenements metier vers l'exchange topic {@link OliveMessaging#EXCHANGE}.
 *
 * <p>Le broker n'etant pas sur le chemin critique, un echec de publication est
 * compte puis ignore : la recommandation ou l'irrigation reste persistee et
 * correcte meme si RabbitMQ est indisponible.</p>
 */
public class RabbitEventPublisher implements EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(RabbitEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final AtomicInteger failures = new AtomicInteger();

    public RabbitEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @Override
    public void publishRecommendationDecision(RecommendationDecisionEvent event) {
        send(OliveMessaging.routingKeyForDecision(event.decision()),
                RecommendationDecisionEvent.TYPE, event, event.eventId());
    }

    @Override
    public void publishIrrigationApplication(IrrigationApplicationEvent event) {
        send(OliveMessaging.ROUTING_APPLIQUEE, IrrigationApplicationEvent.TYPE, event,
                event.eventId());
    }

    @Override
    public UUID newEventId() {
        return UUID.randomUUID();
    }

    @Override
    public AtomicInteger failureCount() {
        return failures;
    }

    private void send(String routingKey, String type, Object payload, UUID eventId) {
        try {
            rabbitTemplate.convertAndSend(OliveMessaging.EXCHANGE, routingKey, payload, message -> {
                message.getMessageProperties().setType(type);
                message.getMessageProperties().setMessageId(eventId.toString());
                message.getMessageProperties().setContentEncoding("UTF-8");
                return message;
            });
            log.debug("Evenement publie key={} id={}", routingKey, eventId);
        } catch (RuntimeException e) {
            failures.incrementAndGet();
            log.warn("Publication RabbitMQ impossible key={} id={} : {}", routingKey, eventId,
                    e.getMessage());
        }
    }
}
