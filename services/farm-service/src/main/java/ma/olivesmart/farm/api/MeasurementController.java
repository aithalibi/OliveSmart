package ma.olivesmart.farm.api;

import jakarta.validation.Valid;
import ma.olivesmart.farm.application.MeasurementService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Sondes d'humidite, releves et observations meteorologiques d'une parcelle.
 *
 * <p>Les chemins sont conserves depuis sensor-service et weather-service :
 * irrigation-service appelle {@code /api/v1/sensors/parcels/{id}/freshness}
 * avant de calculer une dose.</p>
 */
@RestController
@RequestMapping("/api/v1")
public class MeasurementController {

    private final MeasurementService measurements;

    public MeasurementController(MeasurementService measurements) {
        this.measurements = measurements;
    }

    // ------------------------------------------------------------- sondes

    @PostMapping("/sensors")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'AGRONOME', 'ADMIN')")
    public ResponseEntity<MeasurementDtos.SensorView> register(
            @Valid @RequestBody MeasurementDtos.RegisterSensorRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(measurements.registerSensor(request));
    }

    @GetMapping("/sensors/parcels/{parcelId}")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'AGRONOME', 'ADMIN', 'PLANIFICATEUR', 'SERVICE')")
    public List<MeasurementDtos.SensorView> sensors(@PathVariable UUID parcelId) {
        return measurements.sensors(parcelId);
    }

    @GetMapping("/sensors/parcels/{parcelId}/freshness")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'AGRONOME', 'ADMIN', 'PLANIFICATEUR', 'SERVICE')")
    public MeasurementDtos.ParcelFreshness freshness(@PathVariable UUID parcelId) {
        return measurements.freshness(parcelId);
    }

    @PostMapping("/sensors/{sensorId}/readings")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'AGRONOME', 'ADMIN', 'SERVICE')")
    public ResponseEntity<MeasurementDtos.ReadingView> ingest(
            @PathVariable UUID sensorId,
            @Valid @RequestBody MeasurementDtos.IngestReadingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(measurements.ingestReading(sensorId, request));
    }

    @GetMapping("/readings")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'AGRONOME', 'ADMIN', 'PLANIFICATEUR', 'SERVICE')")
    public List<MeasurementDtos.ReadingView> readings(@RequestParam UUID parcelId) {
        return measurements.readings(parcelId);
    }

    // ------------------------------------------------------------- meteo

    @PutMapping("/weather/parcels/{parcelId}/observations")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'AGRONOME', 'ADMIN')")
    public MeasurementDtos.WeatherObservationView upsertObservation(
            @PathVariable UUID parcelId,
            @Valid @RequestBody MeasurementDtos.WeatherObservationRequest request) {
        return measurements.upsertObservation(parcelId, request);
    }

    @GetMapping("/weather/parcels/{parcelId}/observations")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'AGRONOME', 'ADMIN', 'PLANIFICATEUR', 'SERVICE')")
    public List<MeasurementDtos.WeatherObservationView> observations(
            @PathVariable UUID parcelId,
            @RequestParam(defaultValue = "14") int days) {
        return measurements.observations(parcelId, days);
    }

    // ------------------------------------------------------- previsions

    @GetMapping("/forecasts/parcels/{parcelId}")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'AGRONOME', 'ADMIN', 'PLANIFICATEUR', 'SERVICE')")
    public MeasurementDtos.ForecastView forecast(
            @PathVariable UUID parcelId,
            @RequestParam(defaultValue = "7") int horizonDays) {
        return measurements.forecast(parcelId, horizonDays);
    }

    @GetMapping("/forecasts/parcels/{parcelId}/rain-sum")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'AGRONOME', 'ADMIN', 'PLANIFICATEUR', 'SERVICE')")
    public MeasurementDtos.RainSumView rainSum(
            @PathVariable UUID parcelId,
            @RequestParam(defaultValue = "7") int horizonDays) {
        return measurements.rainSum(parcelId, horizonDays);
    }
}
