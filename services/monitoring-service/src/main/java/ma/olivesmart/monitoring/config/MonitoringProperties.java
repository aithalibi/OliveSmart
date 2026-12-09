package ma.olivesmart.monitoring.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Seuils de supervision.
 *
 * @param heartbeatUpThreshold duree pendant laquelle un battement est considere comme vivant
 * @param sensorFreshnessTtl   age maximal d'une mesure de capteur avant peremption
 * @param weatherFreshnessTtl  age maximal d'une donnee meteo avant peremption
 */
@ConfigurationProperties(prefix = "olivesmart.monitoring")
public record MonitoringProperties(
        Duration heartbeatUpThreshold,
        Duration sensorFreshnessTtl,
        Duration weatherFreshnessTtl
) {

    public MonitoringProperties {
        if (heartbeatUpThreshold == null) {
            heartbeatUpThreshold = Duration.ofSeconds(90);
        }
        if (sensorFreshnessTtl == null) {
            sensorFreshnessTtl = Duration.ofHours(6);
        }
        if (weatherFreshnessTtl == null) {
            weatherFreshnessTtl = Duration.ofHours(24);
        }
    }
}
