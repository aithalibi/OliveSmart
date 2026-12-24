package ma.olivesmart.common.messaging.config;

import ma.olivesmart.common.messaging.OliveMessaging;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topologie RabbitMQ et serialisation JSON des evenements metier.
 *
 * <p>Desactivee par {@code olivesmart.messaging.enabled=false} : les services
 * restent alors demarrables sans broker, ce qui preserve les tests isoles et le
 * mode de secours. Par defaut la messagerie est activee.</p>
 */
@AutoConfiguration
@ConditionalOnProperty(name = "olivesmart.messaging.enabled", havingValue = "true", matchIfMissing = true)
public class RabbitTopologyConfiguration {

    /** Exchange topic unique du domaine. */
    @Bean
    public TopicExchange oliveSmartEventsExchange() {
        return new TopicExchange(OliveMessaging.EXCHANGE, true, false);
    }

    /** File d'audit des decisions agronomiques. */
    @Bean
    public Queue irrigationDecisionsQueue() {
        return new Queue(OliveMessaging.QUEUE_DECISIONS, true);
    }

    /** File d'audit des irrigations declarees. */
    @Bean
    public Queue irrigationApplicationsQueue() {
        return new Queue(OliveMessaging.QUEUE_APPLICATIONS, true);
    }

    @Bean
    public Binding decisionsBinding(Queue irrigationDecisionsQueue,
                                    TopicExchange oliveSmartEventsExchange) {
        return BindingBuilder.bind(irrigationDecisionsQueue)
                .to(oliveSmartEventsExchange)
                .with(OliveMessaging.ROUTING_DECISION_PATTERN);
    }

    @Bean
    public Binding applicationsBinding(Queue irrigationApplicationsQueue,
                                       TopicExchange oliveSmartEventsExchange) {
        return BindingBuilder.bind(irrigationApplicationsQueue)
                .to(oliveSmartEventsExchange)
                .with(OliveMessaging.ROUTING_APPLIQUEE);
    }

    /** Les evenements circulent en JSON, jamais en Java serialise. */
    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory,
                                         MessageConverter jsonMessageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter);
        return template;
    }
}
