package ma.olivesmart.irrigation.api;

import jakarta.validation.Valid;
import ma.olivesmart.common.domain.irrigation.StatutRecommandation;
import ma.olivesmart.irrigation.application.IrrigationService;
import ma.olivesmart.irrigation.api.IrrigationDtos.ApplicationRequest;
import ma.olivesmart.irrigation.api.IrrigationDtos.ApplicationView;
import ma.olivesmart.irrigation.api.IrrigationDtos.DecisionRequest;
import ma.olivesmart.irrigation.api.IrrigationDtos.ModelStatusView;
import ma.olivesmart.irrigation.api.IrrigationDtos.ParcelScheduleView;
import ma.olivesmart.irrigation.api.IrrigationDtos.RecommendationRequest;
import ma.olivesmart.irrigation.api.IrrigationDtos.RecommendationTraceView;
import ma.olivesmart.irrigation.api.IrrigationDtos.RecommendationView;
import ma.olivesmart.irrigation.api.IrrigationDtos.SafetyParameterUpdate;
import ma.olivesmart.irrigation.api.IrrigationDtos.SafetyParameterView;
import ma.olivesmart.irrigation.api.IrrigationDtos.WaterBalanceView;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/irrigation")
public class IrrigationController {

    private final IrrigationService service;

    public IrrigationController(IrrigationService service) {
        this.service = service;
    }

    @PostMapping("/recommendations")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'ADMIN', 'PLANIFICATEUR', 'AGRONOME', 'SERVICE')")
    public ResponseEntity<RecommendationView> recommend(
            @Valid @RequestBody RecommendationRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.recommend(request, correlationId));
    }

    @GetMapping("/recommendations")
    public List<RecommendationView> list(
            @RequestParam(required = false) UUID parcelId,
            @RequestParam(required = false) StatutRecommandation status) {
        return service.list(parcelId, status);
    }

    @GetMapping("/recommendations/{id}")
    public RecommendationView find(@PathVariable UUID id) {
        return service.find(id);
    }

    @GetMapping("/recommendations/{id}/trace")
    public RecommendationTraceView trace(@PathVariable UUID id) {
        return service.trace(id);
    }

    @PostMapping("/recommendations/{id}/decision")
    @PreAuthorize("hasAnyRole('ADMIN', 'AGRONOME')")
    public RecommendationView decide(@PathVariable UUID id,
                                     @Valid @RequestBody DecisionRequest request,
                                     @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return service.decide(id, request, correlationId);
    }

    @PostMapping("/applications")
    @PreAuthorize("hasAnyRole('ADMIN', 'AGRONOME', 'EXPLOITANT')")
    public ResponseEntity<ApplicationView> declareApplication(
            @Valid @RequestBody ApplicationRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.declareApplication(request, correlationId));
    }

    @GetMapping("/applications")
    public List<ApplicationView> applications(@RequestParam(required = false) UUID parcelId) {
        return service.applications(parcelId);
    }

    @GetMapping("/parcels/{id}/water-balance")
    public WaterBalanceView waterBalance(@PathVariable UUID id,
                                         @RequestParam(required = false) Integer windowDays) {
        return service.waterBalance(id, windowDays);
    }

    @GetMapping("/safety-rules")
    public List<SafetyParameterView> safetyRules() {
        return service.safetyRules();
    }

    /** Planning consolide multi-parcelles pour le tableau de bord agronome. */
    @GetMapping("/schedule")
    public List<ParcelScheduleView> schedule(@RequestParam List<UUID> parcelIds,
                                             @RequestParam(required = false) Integer windowDays) {
        return service.schedule(parcelIds, windowDays);
    }

    @PutMapping("/safety-rules")
    @PreAuthorize("hasAnyRole('ADMIN', 'ML_ENGINEER')")
    public SafetyParameterView updateSafetyRule(@Valid @RequestBody SafetyParameterUpdate request) {
        return service.updateSafetyRule(request);
    }

    /** Etat du worker ML : joignabilite et version du modele servi. */
    @GetMapping("/model-status")
    public ModelStatusView modelStatus() {
        return service.modelStatus();
    }}
