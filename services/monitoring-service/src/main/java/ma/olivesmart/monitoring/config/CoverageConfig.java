package ma.olivesmart.monitoring.config;

import ma.olivesmart.monitoring.domain.CoverageTracker;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Le suivi de couverture vit en memoire : un unique exemplaire partage par les
 * consommateurs et l'API garantit une vue coherente.
 */
@Configuration
public class CoverageConfig {

    @Bean
    public CoverageTracker coverageTracker(MonitoringProperties properties) {
        return new CoverageTracker(properties.sensorFreshnessTtl(), properties.weatherFreshnessTtl());
    }
}
