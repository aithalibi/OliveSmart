package ma.olivesmart.irrigation.config;

import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import ma.olivesmart.common.messaging.event.MessagingTopology;

/** Declarations AMQP propres au domaine irrigation. */
@Configuration
public class IrrigationMessagingConfig {

    @Bean
    public Declarables irrigationTopology() {
        return new Declarables(
                new TopicExchange(MessagingTopology.IRRIGATION_EXCHANGE, true, false),
                new TopicExchange(MessagingTopology.RECOMMENDATION_EXCHANGE, true, false));
    }
}
