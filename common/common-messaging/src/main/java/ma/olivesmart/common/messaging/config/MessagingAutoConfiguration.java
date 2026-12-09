package ma.olivesmart.common.messaging.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.olivesmart.common.messaging.event.MessagingTopology;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.FanoutExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Topologie RabbitMQ partagee.
 *
 * <p>Declarer les echanges de maniere idempotente dans chaque service simplifie
 * le demarrage : le premier arrive cree la topologie, les suivants la retrouvent
 * a l'identique. La file de messages morts recoit les evenements rejetes apres
 * epuisement des tentatives (politique de reprise geree par chaque consommateur).</p>
 */
@AutoConfiguration
public class MessagingAutoConfiguration {

    @Bean
    public Jackson2JsonMessageConverter jsonMessageConverter(ObjectMapper mapper) {
        return new Jackson2JsonMessageConverter(mapper);
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory,
                                         Jackson2JsonMessageConverter converter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(converter);
        return template;
    }

    @Bean
    public Declarables oliveSmartTopology() {
        TopicExchange parcel = new TopicExchange(MessagingTopology.PARCEL_EXCHANGE, true, false);
        TopicExchange recommendation = new TopicExchange(MessagingTopology.RECOMMENDATION_EXCHANGE, true, false);
        TopicExchange alert = new TopicExchange(MessagingTopology.ALERT_EXCHANGE, true, false);
        TopicExchange auth = new TopicExchange(MessagingTopology.AUTH_EXCHANGE, true, false);
        FanoutExchange model = new FanoutExchange(MessagingTopology.MODEL_EXCHANGE, true, false);

        DirectExchange dlx = new DirectExchange(MessagingTopology.DEAD_LETTER_EXCHANGE, true, false);
        Queue dlq = QueueBuilder.durable(MessagingTopology.DEAD_LETTER_QUEUE).build();
        Binding dlqBinding = BindingBuilder.bind(dlq).to(dlx)
                .with(MessagingTopology.DEAD_LETTER_QUEUE);

        return new Declarables(parcel, recommendation, alert, auth, model, dlx, dlq, dlqBinding);
    }
}
