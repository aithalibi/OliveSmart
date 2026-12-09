package ma.olivesmart.recommendation.infrastructure;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import ma.olivesmart.recommendation.domain.DailyWeather;

/**
 * Port de lecture des previsions meteo. Deux implementations sont prevues :
 * l'appel HTTP a forecast-service et un repli climatologique local afin qu'une
 * panne amont degrade la reponse au lieu de la faire echouer.
 */
public interface WeatherPort {

    /**
     * Previsions journalieres pour une parcelle.
     *
     * @param parcelId    parcelle ciblee
     * @param from        premier jour demande
     * @param horizonDays nombre de jours
     * @return liste ordonnee, eventuellement vide si aucune source ne repond
     */
    List<DailyWeather> fetch(UUID parcelId, LocalDate from, int horizonDays);
}
