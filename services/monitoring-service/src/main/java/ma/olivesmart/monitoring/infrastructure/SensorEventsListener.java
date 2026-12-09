package ma.olivesmart.monitoring.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.olivesmart.common.messaging.event.DomainEvent;
import ma.olivesmart.common.messaging.event.Events;
import ma.olivesmart.common.messaging.event.MessagingTopology;
import ma.olivesmart.monitoring.application.CoverageService;
import ma.olivesmart.monitoring.domain.CoverageSnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Consommateur des evenements de capteurs.
 *
 * <p>La charge utile est lue sous forme de {@link Map} : le service reste
 * decouple des classes d'evenements du service capteurs et tolere les evolutions
 * additives de leur contrat.</p>
 */
@Component
public class SensorEventsListener {

    public static final String SENSOR_EXCHANGE = "sensor.events";
    public static final String QUEUE = "monitoring.sensor.events";
    public static final String ROUTING_READING = "reading.ingested";
    public static final String ROUTING_STALE = "sensor.stale";

    public static final String MONITORING_EXCHANGE = "monitoring.events";
    public static final String ROUTING_COVERAGE_DEGRADED = "coverage.degraded";

    private static final Logger log = LoggerFactory.getLogger(SensorEventsListener.class);

    /** Le detail par capteur n'est pas connu de ce service : on raisonne par parcelle. */
    private static final int SENSORS_TRACKED = 1;

    private final ObjectMapper objectMapper;
    private final CoverageService coverageService;
    private final RabbitTemplate rabbitTemplate;

    public SensorEventsListener(ObjectMapper objectMapper, CoverageService coverageService,
                                RabbitTemplate rabbitTemplate) {
        this.objectMapper = objectMapper;
        this.coverageService = coverageService;
        this.rabbitTemplate = rabbitTemplate;
    }

    @RabbitListener(queues = QUEUE)
    public void onSensorEvent(Object raw) {
        Map<String, Object> event = toMap(raw);
        String eventType = asText(event.get("eventType"));
        UUID parcelId = asUuid(event.get("parcelId"));
        if (parcelId == null || eventType == null) {
            log.warn("Evenement capteur ignore : type ou parcelle absent");
            return;
        }
        Instant now = Instant.now();
        Instant occurredAt = Optional.ofNullable(asInstant(event.get("occurredAt"))).orElse(now);

        if (ROUTING_READING.equals(eventType)) {
            coverageService.recordSensorReading(parcelId, readingInstant(event, occurredAt), now)
                    .ifPresent(snapshot -> publishDegraded(snapshot, event));
        } else if (ROUTING_STALE.equals(eventType)) {
            coverageService.recordStale(parcelId, occurredAt);
            coverageService.snapshotQuietly(parcelId, now).ifPresent(snapshot -> {
                if (snapshot.degraded()) {
                    publishDegraded(snapshot, event);
                }
            });
        } else {
            log.debug("Evenement capteur non traite : {}", eventType);
        }
    }

    private Instant readingInstant(Map<String, Object> event, Instant fallback) {
        Object payload = event.get("payload");
        if (payload instanceof Map<?, ?> map) {
            Instant measuredAt = asInstant(map.get("measuredAt"));
            if (measuredAt != null) {
                return measuredAt;
            }
        }
        return fallback;
    }

    private void publishDegraded(CoverageSnapshot snapshot, Map<String, Object> source) {
        Events.CoverageDegraded payload = new Events.CoverageDegraded(
                snapshot.parcelId(), snapshot.sensorFresh() ? SENSORS_TRACKED : 0, SENSORS_TRACKED);
        DomainEvent<Events.CoverageDegraded> event = DomainEvent.of(
                "CoverageDegraded", snapshot.parcelId(), asText(source.get("correlationId")), payload);
        rabbitTemplate.convertAndSend(MONITORING_EXCHANGE, ROUTING_COVERAGE_DEGRADED, event);
        log.warn("Publication CoverageDegraded pour la parcelle {}", snapshot.parcelId());
    }

    private Map<String, Object> toMap(Object raw) {
        return objectMapper.convertValue(raw,
                objectMapper.getTypeFactory().constructMapType(Map.class, String.class, Object.class));
    }

    static String asText(Object value) {
        return value == null ? null : value.toString();
    }

    static UUID asUuid(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return value instanceof UUID uuid ? uuid : UUID.fromString(value.toString());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    static Instant asInstant(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return Instant.ofEpochMilli(number.longValue());
        }
        try {
            return Instant.parse(value.toString());
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** Declaration locale : file durable, echange topic et echange de sortie. */
    @Configuration
    public static class Topology {

        @Bean
        public Declarables sensorEventsTopology() {
            TopicExchange sensorExchange = new TopicExchange(SENSOR_EXCHANGE, true, false);
            TopicExchange monitoringExchange = new TopicExchange(MONITORING_EXCHANGE, true, false);
            Queue queue = QueueBuilder.durable(QUEUE).build();
            Binding reading = BindingBuilder.bind(queue).to(sensorExchange).with(ROUTING_READING);
            Binding stale = BindingBuilder.bind(queue).to(sensorExchange).with(ROUTING_STALE);
            return new Declarables(sensorExchange, monitoringExchange, queue, reading, stale);
        }
    }
}
