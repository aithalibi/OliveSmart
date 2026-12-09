package ma.olivesmart.monitoring.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Battement de coeur d'une instance de service du parc. */
@Entity
@Table(name = "service_heartbeat")
public class ServiceHeartbeat {

    @Id
    private Long id;

    @Column(name = "service_name", nullable = false, length = 60)
    private String serviceName;

    @Column(name = "instance_id", nullable = false, length = 120)
    private String instanceId;

    @Column(name = "reported_at", nullable = false)
    private Instant reportedAt;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "latency_ms")
    private Integer latencyMs;

    @Column(name = "error_count")
    private Integer errorCount;

    protected ServiceHeartbeat() {
        // requis par JPA
    }

    public ServiceHeartbeat(String serviceName, String instanceId, Instant reportedAt,
                            String status, Integer latencyMs, Integer errorCount) {
        this.serviceName = serviceName;
        this.instanceId = instanceId;
        this.reportedAt = reportedAt;
        this.status = status;
        this.latencyMs = latencyMs;
        this.errorCount = errorCount;
    }

    public Long getId() {
        return id;
    }

    public String getServiceName() {
        return serviceName;
    }

    public String getInstanceId() {
        return instanceId;
    }

    public Instant getReportedAt() {
        return reportedAt;
    }

    public String getStatus() {
        return status;
    }

    public Integer getLatencyMs() {
        return latencyMs;
    }

    public Integer getErrorCount() {
        return errorCount;
    }
}
