package ma.olivesmart.common.messaging;

import ma.olivesmart.common.messaging.event.IrrigationApplicationEvent;
import ma.olivesmart.common.messaging.event.RecommendationDecisionEvent;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Publie les evenements metier sur le bus RabbitMQ.
 *
 * <p>Une publication ne doit jamais faire echouer le cas d'usage metier : toute
 * erreur de broker est journalisee puis avalee. Le broker est un canal de
 * diffusion, pas une dependance critique du chemin d'ecriture.</p>
 */
/**
 * Fabrique un identifiant d'evenement, injectable pour les tests.
 */
public interface EventPublisher {

    void publishRecommendationDecision(RecommendationDecisionEvent event);

    void publishIrrigationApplication(IrrigationApplicationEvent event);

    /** Fabrique un identifiant d'evenement, injectable pour les tests. */
    UUID newEventId();

    /**
     * Compteur des publications ayant echoue, expose en metrique de sante.
     *
     * @return compteur cumule des echecs depuis le demarrage
     */
    AtomicInteger failureCount();

    /** Publieur inactif : utilise quand {@code olivesmart.messaging.enabled=false}. */
    static EventPublisher noop() {
        AtomicInteger counter = new AtomicInteger();
        return new EventPublisher() {
            @Override
            public void publishRecommendationDecision(RecommendationDecisionEvent event) {
                // no-op volontaire
            }

            @Override
            public void publishIrrigationApplication(IrrigationApplicationEvent event) {
                // no-op volontaire
            }

            @Override
            public UUID newEventId() {
                return UUID.randomUUID();
            }

            @Override
            public AtomicInteger failureCount() {
                return counter;
            }
        };
    }
}
