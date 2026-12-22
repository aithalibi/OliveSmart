package ma.olivesmart.sensor.api;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Contrats d'entree et de sortie de l'API des capteurs. */
public final class SensorDtos {

    private SensorDtos() {
    }

    public record RegisterSensorRequest(
            @NotNull(message = "identifiant de parcelle obligatoire")
            UUID parcelId,

            @NotBlank(message = "numero de serie obligatoire")
            @Size(max = 64)
            String serial,

            @NotBlank(message = "type de sonde obligatoire")
            @Size(max = 30)
            String type,

            @Min(value = 0, message = "la profondeur doit etre positive")
            @Max(value = 300, message = "profondeur invraisemblable")
            int depthCm
    ) {
    }

    public record IngestReadingRequest(
            @NotNull(message = "horodatage de mesure obligatoire")
            @PastOrPresent(message = "la mesure ne peut pas etre dans le futur")
            Instant measuredAt,

            @DecimalMin(value = "0.0", message = "humidite minimale 0")
            @DecimalMax(value = "100.0", message = "humidite maximale 100")
            double humidityPct,

            Double temperatureC
    ) {
    }

    public record SensorView(
            UUID id,
            UUID parcelId,
            String serial,
            String type,
            int depthCm,
            Instant installedAt,
            boolean active
    ) {
    }

    public record ReadingView(
            long id,
            UUID sensorId,
            Instant measuredAt,
            double humidityPct,
            Double temperatureC
    ) {
    }

    public record SensorFreshness(
            UUID sensorId,
            String serial,
            Instant lastMeasuredAt,
            boolean stale,
            long ageHours,
            Double humidityPct,
            Double temperatureC
    ) {
    }

    public record ParcelFreshness(
            UUID parcelId,
            List<SensorFreshness> sensors,
            long mostRecentAgeHours,
            boolean anyStale
    ) {
    }
}
