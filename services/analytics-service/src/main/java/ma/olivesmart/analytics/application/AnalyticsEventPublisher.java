package ma.olivesmart.analytics.application;

import ma.olivesmart.analytics.api.AnalyticsDtos.AlertView;
import ma.olivesmart.analytics.api.AnalyticsDtos.RecalibrationView;
import ma.olivesmart.common.messaging.event.Events;
import ma.olivesmart.common.messaging.event.MessagingTopology;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** Publie les evenements analytics sur l'echange dedie. */
@Component
public class AnalyticsEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsEventPublisher.class);

    private final RabbitTemplate rabbit;

    public AnalyticsEventPublisher(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    /** Notifie la degradation de qualite (BPMN 4). */
    public void qualityDegraded(String modelCode, String modelVersion, AlertView worst) {
        publish(MessagingTopology.PKG_ANALYTICS + ".quality.degraded",
                new Events.QualityDegraded(null, modelCode, modelVersion, worst.metric(),
                        worst.value(), worst.threshold(), 0));
    }

    /** Demande une recalibration de la fenetre glissante. */
    public void recalibrationRequested(RecalibrationView request) {
        publish(MessagingTopology.PKG_ANALYTICS + ".recalibration.requested",
                new Events.RecalibrationRequested(request.modelCode(), request.modelVersion(),
                        request.reason(), request.windowDays()));
    }

    private void publish(String routingKey, Object payload) {
        try {
            rabbit.convertAndSend(MessagingTopology.ANALYTICS_EXCHANGE, routingKey, payload);
        } catch (RuntimeException e) {
            log.warn("Echec de publication {} : {}", routingKey, e.getMessage());
        }
    }
}
