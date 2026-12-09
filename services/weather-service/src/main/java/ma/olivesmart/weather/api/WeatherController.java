package ma.olivesmart.weather.api;

import jakarta.validation.Valid;
import ma.olivesmart.weather.application.Et0Result;
import ma.olivesmart.weather.application.WeatherService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/weather")
public class WeatherController {

    private final WeatherService weatherService;

    public WeatherController(WeatherService weatherService) {
        this.weatherService = weatherService;
    }

    /** Ingere une observation journaliere et renvoie le resultat ET0 du jour. */
    @PostMapping("/observations")
    public ResponseEntity<Et0Result> ingest(@Valid @RequestBody WeatherDtos.ObservationRequest request,
                                            @RequestHeader(value = "X-Correlation-Id", required = false)
                                            String correlationId) {
        Et0Result result = weatherService.ingest(request, correlationId);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    /** Serie ET0 d'une station sur une plage de dates (maximum 366 jours). */
    @GetMapping("/et0")
    public List<Et0Result> et0(@RequestParam String stationId,
                               @RequestParam double lat,
                               @RequestParam double lon,
                               @RequestParam double elevation,
                               @RequestParam(required = false) LocalDate from,
                               @RequestParam(required = false) LocalDate to) {
        return weatherService.et0(stationId, lat, lon, elevation, from, to);
    }

    /** Observations brutes d'une station sur une plage de dates. */
    @GetMapping("/observations")
    public List<WeatherDtos.ObservationView> observations(@RequestParam String stationId,
                                                          @RequestParam(required = false) LocalDate from,
                                                          @RequestParam(required = false) LocalDate to) {
        return weatherService.observations(stationId, from, to);
    }
}
