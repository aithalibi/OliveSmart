package ma.olivesmart.farm.api;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Contrats HTTP des mesures terrain et des previsions, absorbes depuis les
 * anciens services weather / sensor / forecast.
 *
 * <p>Les noms de champs reproduisent ceux consommes par irrigation-service
 * ({@code days[].et0Mm}, {@code days[].rainMm}, {@code sensors[].humidityPct})
 * afin que le basculement soit transparent.</p>
 */
public final class MeasurementDtos {

    private MeasurementDtos() {
    }

    /** Saisie manuelle d'un releve meteorologique journalier pour une parcelle. */
    public record WeatherObservationRequest(
            @NotNull LocalDate day,
            Double tmaxC,
            Double tminC,
            @DecimalMin("0") @DecimalMax("100") Double humidityPct,
            @DecimalMin("0") Double windMs,
            @DecimalMin("0") Double solarMj,
            @DecimalMin("0") double rainfallMm,
            @DecimalMin("0") Double et0Mm) {
    }

    public record WeatherObservationView(
            Long id,
            UUID parcelId,
            String stationId,
            LocalDate day,
            Double tmeanC,
            Double tmaxC,
            Double tminC,
            Double humidityPct,
            Double windMs,
            Double solarMj,
            double rainfallMm,
            Double et0Mm,
            String source) {

        public static WeatherObservationView of(ma.olivesmart.farm.domain.WeatherObservation o) {
            return new WeatherObservationView(o.getId(), o.getParcelId(), o.getStationId(),
                    o.getDay(), o.getTmeanC(), o.getTmaxC(), o.getTminC(), o.getHumidityPct(),
                    o.getWindMs(), o.getSolarMj(), o.getRainfallMm(), o.getEt0Mm(),
                    o.getSource().name());
        }
    }

    public record RegisterSensorRequest(
            @NotNull UUID parcelId,
            @NotBlank String serial,
            String type,
            @Positive int depthCm) {
    }

    public record SensorView(UUID id, UUID parcelId, String serial, String type, int depthCm,
                             Instant installedAt, boolean active) {

        public static SensorView of(ma.olivesmart.farm.domain.Sensor s) {
            return new SensorView(s.getId(), s.getParcelId(), s.getSerial(), s.getType(),
                    s.getDepthCm(), s.getInstalledAt(), s.isActive());
        }
    }

    public record IngestReadingRequest(
            Instant measuredAt,
            @NotNull @DecimalMin("0") @DecimalMax("100") Double humidityPct,
            Double temperatureC) {
    }

    public record ReadingView(Long id, UUID sensorId, UUID parcelId, Instant measuredAt,
                              double humidityPct, Double temperatureC) {

        public static ReadingView of(ma.olivesmart.farm.domain.SensorReading r) {
            return new ReadingView(r.getId(), r.getSensorId(), r.getParcelId(), r.getMeasuredAt(),
                    r.getHumidityPct(), r.getTemperatureC());
        }
    }

    public record SensorFreshness(UUID sensorId, String serial, Double humidityPct,
                                  Instant measuredAt, Double ageHours, boolean stale) {
    }

    /**
     * Fraicheur agregee d'une parcelle.
     *
     * @param mostRecentAgeHours age du releve le plus recent, {@code null} sans releve
     * @param anyStale           vrai si aucune sonde active ou si le releve est perime
     */
    public record ParcelFreshness(UUID parcelId, List<SensorFreshness> sensors,
                                  Double mostRecentAgeHours, boolean anyStale) {
    }

    public record DayPoint(LocalDate day, double tminC, double tmaxC, double humidityPct,
                           double windMs, double solarMj, double rainMm, double et0Mm) {

        public static DayPoint of(ma.olivesmart.farm.domain.DailyForecast f) {
            return new DayPoint(f.getDay(), f.getTminC(), f.getTmaxC(), f.getHumidityPct(),
                    f.getWindMs(), f.getSolarMj(), f.getRainMm(), f.getEt0Mm());
        }
    }

    /**
     * Prevision d'une parcelle sur un horizon.
     *
     * <p>{@code source} vaut {@code ESTIMATED} tant que la prevision provient du
     * generateur climatologique : le front doit l'afficher comme une estimation.</p>
     */
    public record ForecastView(UUID parcelId, LocalDate from, LocalDate to, int horizonDays,
                               double rainSumMm, double et0SumMm, String source,
                               List<DayPoint> days) {
    }

    public record RainSumView(double rainSumMm, boolean exceedsSkipThreshold) {
    }
}
