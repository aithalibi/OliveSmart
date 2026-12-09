package ma.olivesmart.forecast.domain;

import java.time.LocalDate;

/**
 * Point de prevision journalier produit par un fournisseur de prevision.
 *
 * @param day         jour couvert
 * @param tminC       temperature minimale (degC)
 * @param tmaxC       temperature maximale (degC)
 * @param humidityPct humidite relative moyenne (%)
 * @param windMs      vitesse du vent a 2 m (m/s)
 * @param solarMj     rayonnement solaire (MJ m-2 j-1)
 * @param rainMm      pluie (mm)
 * @param et0Mm       evapotranspiration de reference (mm)
 */
public record DailyForecastPoint(
        LocalDate day,
        double tminC,
        double tmaxC,
        double humidityPct,
        double windMs,
        double solarMj,
        double rainMm,
        double et0Mm
) {
}
