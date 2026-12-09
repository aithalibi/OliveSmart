package ma.olivesmart.recommendation.config;

import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import ma.olivesmart.common.messaging.event.MessagingTopology;

/** Declarations AMQP propres au domaine recommandation. */
@Configuration
public class RecommendationMessagingConfig {

    @Bean
    public Declarables recommendationExchanges() {
        return new Declarables(new TopicExchange(MessagingTopology.RECOMMENDATION_EXCHANGE, true, false));
    }
}
