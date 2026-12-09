package ma.olivesmart.weather.api;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import ma.olivesmart.weather.domain.WeatherObservation;

import java.time.Instant;
import java.time.LocalDate;

/** Contrats d'entree et de sortie de l'API meteo. */
public final class WeatherDtos {

    private WeatherDtos() {
    }

    public record ObservationRequest(
            @NotBlank(message = "stationId obligatoire")
            @Size(max = 40, message = "stationId limite a 40 caracteres")
            String stationId,

            @NotNull(message = "day obligatoire")
            LocalDate day,

            @NotNull(message = "tmeanC obligatoire")
            Double tmeanC,

            @NotNull(message = "tmaxC obligatoire")
            Double tmaxC,

            @NotNull(message = "tminC obligatoire")
            Double tminC,

            @NotNull(message = "humidityPct obligatoire")
            @DecimalMin(value = "0", message = "humidite minimale 0")
            @DecimalMax(value = "100", message = "humidite maximale 100")
            Double humidityPct,

            @NotNull(message = "windMs obligatoire")
            @PositiveOrZero(message = "le vent ne peut pas etre negatif")
            Double windMs,

            @NotNull(message = "solarMj obligatoire")
            @PositiveOrZero(message = "le rayonnement ne peut pas etre negatif")
            Double solarMj,

            @NotNull(message = "rainfallMm obligatoire")
            @PositiveOrZero(message = "la pluie ne peut pas etre negative")
            Double rainfallMm,

            @NotNull(message = "lat obligatoire")
            @DecimalMin(value = "-90", message = "latitude hors bornes")
            @DecimalMax(value = "90", message = "latitude hors bornes")
            Double lat,

            @NotNull(message = "lon obligatoire")
            @DecimalMin(value = "-180", message = "longitude hors bornes")
            @DecimalMax(value = "180", message = "longitude hors bornes")
            Double lon,

            @NotNull(message = "elevationM obligatoire")
            Double elevationM
    ) {
    }

    public record ObservationView(
            Long id,
            String stationId,
            LocalDate day,
            double tmeanC,
            double tmaxC,
            double tminC,
            double humidityPct,
            double windMs,
            double solarMj,
            double rainfallMm,
            double lat,
            double lon,
            double elevationM,
            Instant createdAt
    ) {
        public static ObservationView from(WeatherObservation o) {
            return new ObservationView(o.getId(), o.getStationId(), o.getDay(), o.getTmeanC(), o.getTmaxC(),
                    o.getTminC(), o.getHumidityPct(), o.getWindMs(), o.getSolarMj(), o.getRainfallMm(),
                    o.getLat(), o.getLon(), o.getElevationM(), o.getCreatedAt());
        }
    }
}
