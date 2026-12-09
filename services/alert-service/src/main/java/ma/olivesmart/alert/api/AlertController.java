package ma.olivesmart.alert.api;

import jakarta.validation.Valid;
import ma.olivesmart.alert.application.AlertService;
import ma.olivesmart.alert.domain.Alert;
import ma.olivesmart.alert.domain.AlertStatus;
import ma.olivesmart.alert.domain.Severity;
import ma.olivesmart.common.web.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/alerts")
public class AlertController {

    private final AlertService alertService;

    public AlertController(AlertService alertService) {
        this.alertService = alertService;
    }

    @PostMapping
    public ResponseEntity<AlertDtos.AlertView> raise(@Valid @RequestBody AlertDtos.RaiseAlertRequest request) {
        Alert alert = alertService.raise(request.parcelId(), request.severity(), request.code(), request.message());
        return ResponseEntity.status(HttpStatus.CREATED).body(AlertDtos.AlertView.of(alert));
    }

    @GetMapping
    public List<AlertDtos.AlertView> search(@RequestParam(required = false) UUID parcelId,
                                            @RequestParam(required = false) AlertStatus status,
                                            @RequestParam(required = false) Severity severity) {
        return alertService.search(parcelId, status, severity).stream()
                .map(AlertDtos.AlertView::of)
                .toList();
    }

    @GetMapping("/{id}")
    public AlertDtos.AlertView find(@PathVariable UUID id) {
        return AlertDtos.AlertView.of(alertService.find(id));
    }

    @PostMapping("/{id}/acknowledge")
    public AlertDtos.AlertView acknowledge(@PathVariable UUID id) {
        return AlertDtos.AlertView.of(alertService.acknowledge(id, CurrentUser.requireId()));
    }
}
