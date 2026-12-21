package ma.olivesmart.notification.config;

import ma.olivesmart.common.messaging.event.MessagingTopology;

import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.springframework.amqp.core.BindingBuilder.bind;

/**
 * Topologie du service : une file unique qui agrege les alertes des trois
 * domaines emetteurs (irrigation, analytics, capteurs).
 */
@Configuration
public class NotificationMessagingConfig {

    public static final String NOTIFICATION_QUEUE = "notification.alerts";
    public static final String ROUTING_AWAITING_VALIDATION = "irrigation.recommendation.generated";
    public static final String ROUTING_PROBE_STALE = "sensor.probe.stale";
    public static final String ROUTING_APPLIED = "irrigation.applied";
    public static final String ROUTING_QUALITY_DEGRADED = "analytics.quality.degraded";

    @Bean
    public Declarables notificationTopology() {
        TopicExchange irrigation = new TopicExchange(MessagingTopology.IRRIGATION_EXCHANGE, true, false);
        TopicExchange sensor = new TopicExchange(MessagingTopology.SENSOR_EXCHANGE, true, false);
        TopicExchange analytics = new TopicExchange(MessagingTopology.ANALYTICS_EXCHANGE, true, false);
        Queue queue = QueueBuilder.durable(NOTIFICATION_QUEUE)
                .deadLetterExchange(MessagingTopology.DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(MessagingTopology.DEAD_LETTER_QUEUE)
                .build();
        return new Declarables(irrigation, sensor, analytics, queue,
                bind(queue).to(irrigation).with(ROUTING_AWAITING_VALIDATION),
                bind(queue).to(irrigation).with(ROUTING_APPLIED),
                bind(queue).to(sensor).with(ROUTING_PROBE_STALE),
                bind(queue).to(analytics).with(ROUTING_QUALITY_DEGRADED));
    }
}
