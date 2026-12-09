package ma.olivesmart.sensor.config;

import ma.olivesmart.common.messaging.event.DomainEvent;
import ma.olivesmart.common.messaging.event.Events;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topologie de l'echange {@code sensor.events} et publication des evenements capteurs.
 */
@Configuration
public class SensorMessagingConfig {

    public static final String SENSOR_EXCHANGE = "sensor.events";
    public static final String ROUTING_REGISTERED = "sensor.registered";
    public static final String ROUTING_READING_INGESTED = "reading.ingested";
    public static final String ROUTING_STALE = "sensor.stale";

    @Bean
    public Declarables sensorTopology() {
        TopicExchange sensor = new TopicExchange(SENSOR_EXCHANGE, true, false);

        // Copie durable des releves, utile a la couche parcelle pour le calcul de dose.
        Queue parcelReadings = QueueBuilder.durable("parcel.sensor.readings").build();
        Binding readingsBinding = BindingBuilder.bind(parcelReadings).to(sensor)
                .with(ROUTING_READING_INGESTED);
        Binding staleBinding = BindingBuilder.bind(parcelReadings).to(sensor)
                .with(ROUTING_STALE);

        return new Declarables(sensor, parcelReadings, readingsBinding, staleBinding);
    }

    @Bean
    public SensorEventPublisher sensorEventPublisher(RabbitTemplate rabbitTemplate) {
        return new SensorEventPublisher(rabbitTemplate);
    }

    /** Publication des trois evenements capteurs, centralisee pour rester coherente. */
    public static final class SensorEventPublisher {

        private final RabbitTemplate rabbitTemplate;

        public SensorEventPublisher(RabbitTemplate rabbitTemplate) {
            this.rabbitTemplate = rabbitTemplate;
        }

        public void sensorRegistered(Events.SensorRegistered payload) {
            DomainEvent<Events.SensorRegistered> event = DomainEvent.of("SensorRegistered",
                    payload.parcelId(), null, payload);
            rabbitTemplate.convertAndSend(SENSOR_EXCHANGE, ROUTING_REGISTERED, event);
        }

        public void readingIngested(Events.SensorReadingIngested payload) {
            DomainEvent<Events.SensorReadingIngested> event = DomainEvent.of("SensorReadingIngested",
                    payload.parcelId(), null, payload);
            rabbitTemplate.convertAndSend(SENSOR_EXCHANGE, ROUTING_READING_INGESTED, event);
        }

        public void sensorStale(Events.SensorStale payload) {
            DomainEvent<Events.SensorStale> event = DomainEvent.of("SensorStale",
                    payload.parcelId(), null, payload);
            rabbitTemplate.convertAndSend(SENSOR_EXCHANGE, ROUTING_STALE, event);
        }
    }
}
