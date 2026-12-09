package ma.olivesmart.forecast.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Parametres du modele de prevision climatologique.
 *
 * @param modelVersion identifiant de version publie dans les evenements
 * @param latitude     latitude de reference de la plaine du Haouz (degres decimaux)
 * @param longitude    longitude de reference de la plaine du Haouz (degres decimaux)
 * @param elevationM   altitude de reference (m)
 */
@ConfigurationProperties(prefix = "olivesmart.forecast")
public record ForecastProperties(
        String modelVersion,
        double latitude,
        double longitude,
        double elevationM
) {
}
