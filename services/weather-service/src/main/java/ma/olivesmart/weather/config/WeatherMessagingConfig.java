package ma.olivesmart.weather.config;

import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topologie locale meteo.
 *
 * <p>La topologie partagee ne declare pas d'echange meteo : ce service cree le sien,
 * de maniere idempotente et durable, afin que les consommateurs puissent s'y lier
 * (cle {@code et0.computed} pour les resultats, {@code weather.fetch.failed} pour
 * les incidents de collecte).</p>
 */
@Configuration
public class WeatherMessagingConfig {

    public static final String WEATHER_EXCHANGE = "weather.et0";

    @Bean
    public Declarables weatherTopology() {
        TopicExchange weather = new TopicExchange(WEATHER_EXCHANGE, true, false);
        return new Declarables(weather);
    }
}
