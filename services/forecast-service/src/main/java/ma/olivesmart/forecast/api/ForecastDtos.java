package ma.olivesmart.forecast.api;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Contrats de sortie de l'API de prevision. */
public final class ForecastDtos {

    private ForecastDtos() {
    }

    public record DayPoint(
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

    public record ForecastView(
            UUID parcelId,
            LocalDate from,
            LocalDate to,
            int horizonDays,
            double rainSumMm,
            double et0SumMm,
            List<DayPoint> days
    ) {
    }

    public record RainSumView(double rainSumMm, boolean exceedsSkipThreshold) {
    }
}
