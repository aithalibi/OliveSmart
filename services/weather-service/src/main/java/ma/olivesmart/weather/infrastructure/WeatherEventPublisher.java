package ma.olivesmart.weather.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.olivesmart.common.messaging.event.DomainEvent;
import ma.olivesmart.common.messaging.event.Events;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Publication des evenements meteo.
 *
 * <p>Les echecs de publication ne doivent pas faire echouer l'ingestion :
 * l'observation reste exploitable, l'incident est journalise et signale par un
 * evenement {@code WeatherFetchFailed}.</p>
 */
@Component
public class WeatherEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(WeatherEventPublisher.class);

    static final String EXCHANGE = "weather.et0";
    static final String ROUTING_ET0_COMPUTED = "et0.computed";
    static final String ROUTING_FETCH_FAILED = "weather.fetch.failed";

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public WeatherEventPublisher(RabbitTemplate rabbitTemplate, ObjectMapper objectMapper) {
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    public void publishEt0Computed(UUID parcelId, String correlationId, Events.Et0Computed payload) {
        publish(ROUTING_ET0_COMPUTED, DomainEvent.of("Et0Computed", parcelId, correlationId, payload));
    }

    public void publishWeatherFetchFailed(String source, LocalDate day, String reason) {
        publish(ROUTING_FETCH_FAILED, DomainEvent.<Events.WeatherFetchFailed>of(
                "WeatherFetchFailed", null, null, new Events.WeatherFetchFailed(source, day, reason)));
    }

    private void publish(String routingKey, DomainEvent<?> event) {
        try {
            rabbitTemplate.convertAndSend(EXCHANGE, routingKey, objectMapper.writeValueAsString(event));
        } catch (Exception ex) {
            log.warn("Publication de {} impossible (cle {}) : {}", event.eventType(), routingKey, ex.getMessage());
        }
    }
}
