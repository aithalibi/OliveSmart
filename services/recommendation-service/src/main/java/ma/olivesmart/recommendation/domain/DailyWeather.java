package ma.olivesmart.recommendation.domain;

import java.time.LocalDate;

/**
 * Prevision journaliere agregee utilisee par le moteur de dose.
 *
 * @param day    jour concerne
 * @param et0Mm  evapotranspiration de reference (mm/jour)
 * @param rainMm pluie prevue (mm/jour)
 */
public record DailyWeather(LocalDate day, double et0Mm, double rainMm) {
}
