package ma.olivesmart.weather.domain;

import java.time.LocalDate;

/**
 * Synthese meteo journaliere brute d'une station.
 *
 * @param day         jour concerne
 * @param tmeanC      temperature moyenne (degC)
 * @param tmaxC       temperature maximale (degC)
 * @param tminC       temperature minimale (degC)
 * @param humidityPct humidite relative moyenne (%)
 * @param windMs      vent a 2 m (m/s)
 * @param solarMj     rayonnement solaire (MJ m-2 j-1)
 * @param rainfallMm  pluie du jour (mm)
 */
public record DailyWeather(
        LocalDate day,
        double tmeanC,
        double tmaxC,
        double tminC,
        double humidityPct,
        double windMs,
        double solarMj,
        double rainfallMm
) {
}
