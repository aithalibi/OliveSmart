package ma.olivesmart.prediction.api;

import jakarta.validation.Valid;
import ma.olivesmart.prediction.api.PredictionDtos.CalibrationRequest;
import ma.olivesmart.prediction.api.PredictionDtos.CalibrationView;
import ma.olivesmart.prediction.api.PredictionDtos.InferenceStatusView;
import ma.olivesmart.prediction.api.PredictionDtos.ModelVersionView;
import ma.olivesmart.prediction.api.PredictionDtos.ModelView;
import ma.olivesmart.prediction.api.PredictionDtos.PredictionRequest;
import ma.olivesmart.prediction.api.PredictionDtos.PredictionView;
import ma.olivesmart.prediction.api.PredictionDtos.VersionRequest;
import ma.olivesmart.prediction.application.PredictionService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class PredictionController {

    private final PredictionService service;

    public PredictionController(PredictionService service) {
        this.service = service;
    }

    @PostMapping("/api/v1/predictions")
    @PreAuthorize("hasAnyRole('ADMIN', 'ML_ENGINEER', 'PLANIFICATEUR', 'AGRONOME', 'SERVICE')")
    public ResponseEntity<PredictionView> predict(
            @Valid @RequestBody PredictionRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.predict(request, correlationId));
    }

    @GetMapping("/api/v1/predictions")
    public List<PredictionView> predictions(@RequestParam(required = false) UUID parcelId) {
        return service.predictions(parcelId);
    }

    @GetMapping("/api/v1/models")
    public List<ModelView> models() {
        return service.models();
    }

    @GetMapping("/api/v1/models/{code}/versions")
    public List<ModelVersionView> versions(@PathVariable String code) {
        return service.versions(code);
    }

    @PostMapping("/api/v1/models/{code}/versions")
    @PreAuthorize("hasAnyRole('ADMIN', 'ML_ENGINEER')")
    public ResponseEntity<ModelVersionView> registerVersion(@PathVariable String code,
                                                            @Valid @RequestBody VersionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.registerVersion(code, request));
    }

    @PostMapping("/api/v1/models/{code}/versions/{version}/promote")
    @PreAuthorize("hasAnyRole('ADMIN', 'ML_ENGINEER')")
    public ModelVersionView promote(@PathVariable String code, @PathVariable String version) {
        return service.promote(code, version);
    }

    @PostMapping("/api/v1/models/{code}/versions/{version}/archive")
    @PreAuthorize("hasAnyRole('ADMIN', 'ML_ENGINEER')")
    public ModelVersionView archive(@PathVariable String code, @PathVariable String version) {
        return service.archive(code, version);
    }

    @GetMapping("/api/v1/calibrations")
    public List<CalibrationView> calibrations(@RequestParam(required = false) String modelCode) {
        return service.calibrations(modelCode);
    }

    /** Etat du worker d'inference Python qui sert les artefacts OLV-3. */
    @GetMapping("/api/v1/models/inference")
    public InferenceStatusView inferenceStatus() {
        return service.inferenceStatus();
    }

    @PostMapping("/api/v1/calibrations")
    @PreAuthorize("hasAnyRole('ADMIN', 'ML_ENGINEER', 'SERVICE')")
    public ResponseEntity<CalibrationView> calibrate(@Valid @RequestBody CalibrationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.calibrate(request));
    }
}
