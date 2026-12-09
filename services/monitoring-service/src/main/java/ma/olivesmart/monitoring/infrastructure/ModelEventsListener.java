package ma.olivesmart.monitoring.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.olivesmart.common.messaging.event.MessagingTopology;
import ma.olivesmart.monitoring.application.HeartbeatService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.FanoutExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;

/**
 * Consommateur des evenements de modele.
 *
 * <p>La derive d'un modele est un signal critique pour la plateforme : elle est
 * tracee en niveau CRITICAL et materialisee par un battement de coeur de statut
 * DEGRADED formule par le service de monitoring lui-meme.</p>
 */
@Component
public class ModelEventsListener {

    public static final String QUEUE = "monitoring.model.events";
    public static final String MODEL_SERVICE_NAME = "model-monitoring";
    public static final String MODEL_INSTANCE_ID = "monitoring-service";

    private static final Logger log = LoggerFactory.getLogger(ModelEventsListener.class);

    private final ObjectMapper objectMapper;
    private final HeartbeatService heartbeatService;

    public ModelEventsListener(ObjectMapper objectMapper, HeartbeatService heartbeatService) {
        this.objectMapper = objectMapper;
        this.heartbeatService = heartbeatService;
    }

    @RabbitListener(queues = QUEUE)
    public void onModelEvent(Object raw) {
        Map<String, Object> event = objectMapper.convertValue(raw,
                objectMapper.getTypeFactory().constructMapType(Map.class, String.class, Object.class));
        String eventType = SensorEventsListener.asText(event.get("eventType"));
        if (!"ModelDriftDetected".equals(eventType)) {
            log.debug("Evenement de modele non traite : {}", eventType);
            return;
        }

        Map<?, ?> payload = event.get("payload") instanceof Map<?, ?> map ? map : Map.of();
        String modelCode = SensorEventsListener.asText(payload.get("modelCode"));
        String modelVersion = SensorEventsListener.asText(payload.get("modelVersion"));
        String metric = SensorEventsListener.asText(payload.get("metric"));
        String threshold = SensorEventsListener.asText(payload.get("threshold"));

        log.error("CRITICAL - Derive du modele {} version {} : metrique={} seuil={}",
                modelCode, modelVersion, metric, threshold);

        Instant now = Instant.now();
        heartbeatService.record(MODEL_SERVICE_NAME, modelInstanceId(modelCode, modelVersion),
                "DEGRADED", 0, 1, now);
    }

    private static String modelInstanceId(String modelCode, String modelVersion) {
        String code = modelCode == null || modelCode.isBlank() ? MODEL_INSTANCE_ID : modelCode;
        return modelVersion == null || modelVersion.isBlank() ? code : code + "-" + modelVersion;
    }

    /** File durable liee a l'echange fanout des evenements de modele. */
    @Configuration
    public static class Topology {

        @Bean
        public Declarables modelEventsTopology() {
            FanoutExchange modelExchange = new FanoutExchange(MessagingTopology.MODEL_EXCHANGE, true, false);
            Queue queue = QueueBuilder.durable(QUEUE).build();
            Binding binding = BindingBuilder.bind(queue).to(modelExchange);
            return new Declarables(modelExchange, queue, binding);
        }
    }
}
