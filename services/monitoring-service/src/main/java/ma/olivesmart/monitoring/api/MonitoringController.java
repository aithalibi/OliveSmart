package ma.olivesmart.monitoring.api;

import jakarta.validation.Valid;
import ma.olivesmart.monitoring.application.CoverageService;
import ma.olivesmart.monitoring.application.HeartbeatService;
import ma.olivesmart.monitoring.domain.CoverageSnapshot;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/monitoring")
public class MonitoringController {

    private final HeartbeatService heartbeatService;
    private final CoverageService coverageService;

    public MonitoringController(HeartbeatService heartbeatService, CoverageService coverageService) {
        this.heartbeatService = heartbeatService;
        this.coverageService = coverageService;
    }

    @PostMapping("/heartbeats")
    public ResponseEntity<MonitoringDtos.HeartbeatView> reportHeartbeat(
            @Valid @RequestBody MonitoringDtos.HeartbeatRequest request) {
        MonitoringDtos.HeartbeatView view = heartbeatService.record(
                request.serviceName(), request.instanceId(), request.status(),
                request.latencyMs(), request.errorCount(), Instant.now());
        return ResponseEntity.status(HttpStatus.CREATED).body(view);
    }

    @GetMapping("/services")
    public List<MonitoringDtos.ServiceHealth> services() {
        return heartbeatService.services(Instant.now());
    }

    @GetMapping("/coverage/{parcelId}")
    public CoverageSnapshot coverage(@PathVariable UUID parcelId) {
        return coverageService.snapshot(parcelId, Instant.now());
    }

    @GetMapping("/coverage")
    public List<CoverageSnapshot> coverage() {
        return coverageService.snapshots(Instant.now()).values().stream()
                .sorted(Comparator.comparing(CoverageSnapshot::parcelId))
                .toList();
    }
}
