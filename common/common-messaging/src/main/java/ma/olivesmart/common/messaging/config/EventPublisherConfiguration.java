package ma.olivesmart.common.messaging.config;

import ma.olivesmart.common.messaging.EventAuditListener;
import ma.olivesmart.common.messaging.EventPublisher;
import ma.olivesmart.common.messaging.RabbitEventPublisher;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * Active le publieur et le consommateur d'audit selon {@code olivesmart.messaging.enabled}.
 *
 * <p>Quand la messagerie est desactivee, un publieur inactif est injecte : les cas
 * d'usage metier continuent de fonctionner sans broker.</p>
 */
@AutoConfiguration(after = RabbitTopologyConfiguration.class)
public class EventPublisherConfiguration {

    @Bean
    @ConditionalOnProperty(name = "olivesmart.messaging.enabled", havingValue = "false")
    public EventPublisher noopEventPublisher() {
        return EventPublisher.noop();
    }

    @Bean
    @ConditionalOnProperty(name = "olivesmart.messaging.enabled", havingValue = "true",
            matchIfMissing = true)
    public EventPublisher rabbitEventPublisher(RabbitTemplate rabbitTemplate) {
        return new RabbitEventPublisher(rabbitTemplate);
    }

    @Bean
    @ConditionalOnProperty(name = "olivesmart.messaging.enabled", havingValue = "true",
            matchIfMissing = true)
    public EventAuditListener eventAuditListener() {
        return new EventAuditListener();
    }
}
