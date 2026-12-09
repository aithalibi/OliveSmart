package ma.olivesmart.report.config;

import ma.olivesmart.common.messaging.event.MessagingTopology;
import ma.olivesmart.report.infrastructure.AlertEventsListener;
import ma.olivesmart.report.infrastructure.RecommendationEventsListener;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Files du modele de lecture.
 *
 * <p>Les echanges sont declares ici a l'identique pour rester idempotents au demarrage ;
 * chaque file possede sa propre file de messages morts afin d'isoler les evenements rejetes.</p>
 */
@Configuration
public class ReportMessagingConfig {

    public static final String RECOMMENDATION_DLQ = RecommendationEventsListener.QUEUE + ".dlq";
    public static final String ALERT_DLQ = AlertEventsListener.QUEUE + ".dlq";

    private static final String ROUTING_ISSUED = "recommendation.issued";
    private static final String ROUTING_ALERT_RAISED = "alert.raised";
    private static final String ROUTING_ALERT_ACKNOWLEDGED = "alert.acknowledged";

    @Bean
    public Declarables reportTopology() {
        TopicExchange recommendationExchange =
                new TopicExchange(MessagingTopology.RECOMMENDATION_EXCHANGE, true, false);
        TopicExchange alertExchange = new TopicExchange(MessagingTopology.ALERT_EXCHANGE, true, false);
        DirectExchange deadLetterExchange = new DirectExchange(MessagingTopology.DEAD_LETTER_EXCHANGE, true, false);

        Queue recommendationQueue = QueueBuilder.durable(RecommendationEventsListener.QUEUE)
                .deadLetterExchange(MessagingTopology.DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(RECOMMENDATION_DLQ)
                .build();
        Queue alertQueue = QueueBuilder.durable(AlertEventsListener.QUEUE)
                .deadLetterExchange(MessagingTopology.DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(ALERT_DLQ)
                .build();
        Queue recommendationDlq = QueueBuilder.durable(RECOMMENDATION_DLQ).build();
        Queue alertDlq = QueueBuilder.durable(ALERT_DLQ).build();

        Binding recommendationBinding = BindingBuilder.bind(recommendationQueue)
                .to(recommendationExchange).with(ROUTING_ISSUED);
        Binding alertRaisedBinding = BindingBuilder.bind(alertQueue)
                .to(alertExchange).with(ROUTING_ALERT_RAISED);
        Binding alertAcknowledgedBinding = BindingBuilder.bind(alertQueue)
                .to(alertExchange).with(ROUTING_ALERT_ACKNOWLEDGED);
        Binding recommendationDlqBinding = BindingBuilder.bind(recommendationDlq)
                .to(deadLetterExchange).with(RECOMMENDATION_DLQ);
        Binding alertDlqBinding = BindingBuilder.bind(alertDlq)
                .to(deadLetterExchange).with(ALERT_DLQ);

        return new Declarables(recommendationExchange, alertExchange, deadLetterExchange,
                recommendationQueue, alertQueue, recommendationDlq, alertDlq,
                recommendationBinding, alertRaisedBinding, alertAcknowledgedBinding,
                recommendationDlqBinding, alertDlqBinding);
    }
}
