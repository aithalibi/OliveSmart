package ma.olivesmart.monitoring.application;

import java.time.Instant;
import java.util.List;

import ma.olivesmart.monitoring.api.MonitoringDtos;
import ma.olivesmart.monitoring.config.MonitoringProperties;
import ma.olivesmart.monitoring.domain.ServiceHeartbeat;
import ma.olivesmart.monitoring.domain.ServiceHeartbeatRepository;
import ma.olivesmart.monitoring.domain.ServiceStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cas d'usage des battements de coeur des services. */
@Service
public class HeartbeatService {

    private final ServiceHeartbeatRepository repository;
    private final MonitoringProperties properties;

    public HeartbeatService(ServiceHeartbeatRepository repository, MonitoringProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    @Transactional
    public MonitoringDtos.HeartbeatView record(String serviceName, String instanceId, String status,
                                               Integer latencyMs, Integer errorCount, Instant now) {
        ServiceHeartbeat saved = repository.save(new ServiceHeartbeat(
                serviceName.trim(), instanceId.trim(), now,
                ServiceStatus.parse(status, ServiceStatus.UP).name(), latencyMs, errorCount));
        return new MonitoringDtos.HeartbeatView(saved.getId(), saved.getServiceName(), saved.getInstanceId(),
                saved.getReportedAt(), saved.getStatus(), saved.getLatencyMs(), saved.getErrorCount());
    }

    @Transactional(readOnly = true)
    public List<MonitoringDtos.ServiceHealth> services(Instant now) {
        Instant threshold = now.minus(properties.heartbeatUpThreshold());
        return repository.findLatestPerService().stream()
                .map(h -> new MonitoringDtos.ServiceHealth(h.getServiceName(), h.getInstanceId(),
                        h.getReportedAt(), h.getStatus(), h.getLatencyMs(), h.getErrorCount(),
                        !h.getReportedAt().isBefore(threshold)))
                .toList();
    }
}
