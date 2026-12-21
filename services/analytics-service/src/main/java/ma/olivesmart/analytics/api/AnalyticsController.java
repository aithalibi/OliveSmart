package ma.olivesmart.analytics.api;

import ma.olivesmart.analytics.api.AnalyticsDtos.AlertView;
import ma.olivesmart.analytics.api.AnalyticsDtos.CampaignReportView;
import ma.olivesmart.analytics.api.AnalyticsDtos.CoveragePoint;
import ma.olivesmart.analytics.api.AnalyticsDtos.DriftView;
import ma.olivesmart.analytics.api.AnalyticsDtos.ObservationRequest;
import ma.olivesmart.analytics.api.AnalyticsDtos.ObservationView;
import ma.olivesmart.analytics.api.AnalyticsDtos.QualityView;
import ma.olivesmart.analytics.api.AnalyticsDtos.RecalibrationView;
import ma.olivesmart.analytics.application.AnalyticsEventPublisher;
import ma.olivesmart.analytics.application.AnalyticsService;

import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** API du service analytics. */
@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {

    private final AnalyticsService service;
    private final AnalyticsEventPublisher publisher;

    public AnalyticsController(AnalyticsService service, AnalyticsEventPublisher publisher) {
        this.service = service;
        this.publisher = publisher;
    }

    @PostMapping("/observations")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('SERVICE', 'AGRONOME', 'ADMIN')")
    public ObservationView record(@Valid @RequestBody ObservationRequest request) {
        return service.record(request);
    }

    @GetMapping("/observations")
    @PreAuthorize("hasAnyRole('AGRONOME', 'PLANIFICATEUR', 'ML_ENGINEER', 'ADMIN')")
    public List<ObservationView> observations(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to) {
        return service.observations(from, to);
    }

    @GetMapping("/quality")
    @PreAuthorize("hasAnyRole('AGRONOME', 'PLANIFICATEUR', 'ML_ENGINEER', 'ADMIN')")
    public QualityView quality(
            @RequestParam(required = false) String modelCode,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to) {
        return service.quality(modelCode, from, to);
    }

    @GetMapping("/coverage/timeseries")
    @PreAuthorize("hasAnyRole('AGRONOME', 'PLANIFICATEUR', 'ML_ENGINEER', 'ADMIN')")
    public List<CoveragePoint> coverage(
            @RequestParam(required = false) String modelCode,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to) {
        return service.coverageTimeSeries(modelCode, from, to);
    }

    @GetMapping("/drift")
    @PreAuthorize("hasAnyRole('ML_ENGINEER', 'ADMIN')")
    public DriftView drift(
            @RequestParam(required = false) String modelCode,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to) {
        return service.drift(modelCode, from, to);
    }

    @GetMapping("/alerts")
    @PreAuthorize("hasAnyRole('AGRONOME', 'ML_ENGINEER', 'ADMIN')")
    public List<AlertView> alerts(@RequestParam(defaultValue = "false") boolean onlyOpen) {
        return service.alerts(onlyOpen);
    }

    @PostMapping("/alerts/{id}/resolve")
    @PreAuthorize("hasAnyRole('ML_ENGINEER', 'ADMIN')")
    public AlertView resolve(@PathVariable UUID id) {
        return service.resolve(id);
    }

    /** Evalue la qualite, leve les alertes et declenche la recalibration si besoin. */
    @PostMapping("/evaluate")
    @PreAuthorize("hasAnyRole('ML_ENGINEER', 'ADMIN')")
    public List<AlertView> evaluate(@RequestParam String modelCode,
                                    @RequestParam(required = false) String modelVersion) {
        List<AlertView> raised = service.evaluate(modelCode, modelVersion, null, null);
        if (!raised.isEmpty()) {
            publisher.qualityDegraded(modelCode, modelVersion, raised.get(0));
            publisher.recalibrationRequested(service.recalibration(modelCode, modelVersion, null));
        }
        return raised;
    }

    @GetMapping("/recalibrations")
    @PreAuthorize("hasAnyRole('ML_ENGINEER', 'ADMIN')")
    public RecalibrationView recalibration(@RequestParam String modelCode,
                                           @RequestParam(required = false) String modelVersion) {
        return service.recalibration(modelCode, modelVersion, null);
    }

    @GetMapping("/agro-indicators")
    @PreAuthorize("hasAnyRole('AGRONOME', 'PLANIFICATEUR', 'ADMIN')")
    public AnalyticsDtos.AgroIndicatorView agroIndicators(
            @RequestParam(required = false) Integer campaignYear) {
        return service.agroIndicators(campaignYear);
    }

    @GetMapping("/reports/campaign")
    @PreAuthorize("hasAnyRole('AGRONOME', 'PLANIFICATEUR', 'ADMIN')")
    public CampaignReportView campaignReport(@RequestParam(required = false) Integer campaignYear) {
        return service.campaignReport(campaignYear);
    }
}
