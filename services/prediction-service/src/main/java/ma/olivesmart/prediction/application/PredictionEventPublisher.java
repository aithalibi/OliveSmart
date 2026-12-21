package ma.olivesmart.prediction.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import ma.olivesmart.common.messaging.event.Events;
import ma.olivesmart.common.messaging.event.MessagingTopology;

/** Publication des changements de version de modele et des recalibrations. */
@Component
public class PredictionEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(PredictionEventPublisher.class);

    private final RabbitTemplate rabbit;

    public PredictionEventPublisher(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    /**
     * Annonce la promotion d'une version aux consommateurs interesses.
     *
     * @param modelCode  code du modele
     * @param from       version precedemment servie, null si premiere promotion
     * @param to         version promue
     * @param approvedBy acteur ayant approuve
     */
    public void versionPromoted(String modelCode, String from, String to, String approvedBy) {
        publish("model.version.promoted",
                new Events.ModelVersionPromoted(modelCode, from, to, approvedBy));
    }

    /**
     * Signale la fin d'une recalibration conforme.
     *
     * @param modelCode code du modele
     * @param version   version recalibree
     * @param reason    motif de la recalibration
     * @param windowDays fenetre utilisee
     */
    public void recalibrated(String modelCode, String version, String reason, int windowDays) {
        publish("analytics.recalibration.requested",
                new Events.RecalibrationRequested(modelCode, version, reason, windowDays));
    }

    private void publish(String routingKey, Object payload) {
        try {
            rabbit.convertAndSend(MessagingTopology.MODEL_EXCHANGE, routingKey, payload);
        } catch (RuntimeException e) {
            log.warn("Evenement {} non publie : {}", routingKey, e.toString());
        }
    }
}
