package ma.olivesmart.forecast.application;

import ma.olivesmart.forecast.domain.DailyForecastPoint;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Source de prevision journaliere. L'implementation courante est purement
 * climatologique, mais le contrat reste ouvert a un fournisseur externe.
 */
public interface ForecastProvider {

    /**
     * @param parcelId     parcelle concernee, sert de graine au generateur
     * @param from         premier jour couvert
     * @param horizonDays  nombre de jours demandes (1 a 14)
     * @return exactement {@code horizonDays} points, le premier datant de {@code from}
     */
    List<DailyForecastPoint> forecast(UUID parcelId, LocalDate from, int horizonDays);
}
