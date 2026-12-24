package ma.olivesmart.common.messaging;

import ma.olivesmart.common.messaging.event.IrrigationApplicationEvent;
import ma.olivesmart.common.messaging.event.RecommendationDecisionEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;

/**
 * Consommateur d'audit des evenements du bus.
 *
 * <p>Il materialise la consommation reelle : chaque decision et chaque irrigation
 * declaree est journalisee. Un futur service de notification peut lire les memes
 * files sans modifier les producteurs.</p>
 */
public class EventAuditListener {

    private static final Logger log = LoggerFactory.getLogger(EventAuditListener.class);

    @RabbitListener(queues = OliveMessaging.QUEUE_DECISIONS)
    public void onDecision(RecommendationDecisionEvent event) {
        log.info("AUDIT decision={} recommandation={} parcelle={} dose={}mm agronome={}",
                event.decision(), event.recommandationId(), event.parcelId(),
                event.doseMm(), event.agronomeId());
    }

    @RabbitListener(queues = OliveMessaging.QUEUE_APPLICATIONS)
    public void onApplication(IrrigationApplicationEvent event) {
        log.info("AUDIT irrigation parcelle={} volume={}m3 lame={}mm recommandation={}",
                event.parcelId(), event.volumeM3(), event.mmEquivalent(),
                event.recommandationId());
    }
}
