package ma.olivesmart.sensor.api;

import jakarta.validation.Valid;
import ma.olivesmart.sensor.application.SensorService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/sensors")
public class SensorController {

    private final SensorService sensorService;

    public SensorController(SensorService sensorService) {
        this.sensorService = sensorService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'AGRONOME', 'EXPLOITANT')")
    public ResponseEntity<SensorDtos.SensorView> register(@Valid @RequestBody SensorDtos.RegisterSensorRequest request) {
        SensorDtos.SensorView view = sensorService.registerSensor(request.parcelId(), request.serial(),
                request.type(), request.depthCm());
        return ResponseEntity.status(HttpStatus.CREATED).body(view);
    }

    @GetMapping
    public List<SensorDtos.SensorView> list(@RequestParam UUID parcelId) {
        return sensorService.listSensors(parcelId);
    }

    @PostMapping("/{sensorId}/readings")
    @PreAuthorize("hasAnyRole('ADMIN', 'AGRONOME', 'EXPLOITANT', 'SERVICE')")
    public ResponseEntity<SensorDtos.ReadingView> ingest(@PathVariable UUID sensorId,
                                                         @Valid @RequestBody SensorDtos.IngestReadingRequest request) {
        SensorDtos.ReadingView view = sensorService.ingestReading(sensorId, request.measuredAt(),
                request.humidityPct(), request.temperatureC());
        return ResponseEntity.status(HttpStatus.CREATED).body(view);
    }

    @GetMapping("/{sensorId}/readings")
    public List<SensorDtos.ReadingView> readings(@PathVariable UUID sensorId,
                                                 @RequestParam(required = false) Instant from,
                                                 @RequestParam(required = false) Instant to) {
        return sensorService.listReadings(sensorId, from, to);
    }

    @GetMapping("/parcels/{parcelId}/freshness")
    public SensorDtos.ParcelFreshness freshness(@PathVariable UUID parcelId) {
        return sensorService.freshness(parcelId);
    }
}
