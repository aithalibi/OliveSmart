package ma.olivesmart.forecast.config;

import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Topologie locale publiee par forecast-service. */
@Configuration
public class ForecastMessagingConfig {

    public static final String FORECAST_EXCHANGE = "forecast.updates";
    public static final String FORECAST_UPDATED_ROUTING_KEY = "forecast.updated";

    @Bean
    public Declarables forecastTopology() {
        return new Declarables(new TopicExchange(FORECAST_EXCHANGE, true, false));
    }
}
