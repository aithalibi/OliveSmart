package ma.olivesmart.alert.config;

import ma.olivesmart.common.messaging.event.MessagingTopology;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topologie propre a alert-service : la file durable qui transporte les
 * recommandations et les doses plafonnees, source des alertes techniques.
 */
@Configuration
public class AlertMessagingConfig {

    public static final String RECOMMENDATION_FORWARDING_QUEUE = "alert.recommendation.forwarding";
    static final String ROUTING_RECOMMENDATION_ISSUED = "recommendation.issued";
    static final String ROUTING_DOSE_CAPPED = "dose.capped";

    @Bean
    public Declarables alertRecommendationTopology() {
        TopicExchange recommendation = new TopicExchange(MessagingTopology.RECOMMENDATION_EXCHANGE, true, false);
        Queue forwarding = QueueBuilder.durable(RECOMMENDATION_FORWARDING_QUEUE)
                .deadLetterExchange(MessagingTopology.DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(MessagingTopology.DEAD_LETTER_QUEUE)
                .build();
        Binding issued = BindingBuilder.bind(forwarding).to(recommendation)
                .with(ROUTING_RECOMMENDATION_ISSUED);
        Binding capped = BindingBuilder.bind(forwarding).to(recommendation)
                .with(ROUTING_DOSE_CAPPED);
        return new Declarables(recommendation, forwarding, issued, capped);
    }
}
