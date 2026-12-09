package ma.olivesmart.report.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Ligne du journal des alertes, alimentee par les evenements d'alerte. */
@Entity
@Table(name = "alert_log")
public class AlertLogEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "parcel_id", nullable = false)
    private UUID parcelId;

    @Column(name = "alert_id", nullable = false, unique = true)
    private UUID alertId;

    @Column(name = "severity", length = 16)
    private String severity;

    @Column(name = "code", length = 60)
    private String code;

    @Column(name = "raised_at", nullable = false)
    private Instant raisedAt;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    protected AlertLogEntry() {
        // requis par JPA
    }

    public AlertLogEntry(UUID parcelId, UUID alertId, String severity, String code, Instant raisedAt) {
        this.parcelId = parcelId;
        this.alertId = alertId;
        this.severity = severity;
        this.code = code;
        this.raisedAt = raisedAt;
    }

    public Long getId() {
        return id;
    }

    public UUID getParcelId() {
        return parcelId;
    }

    public UUID getAlertId() {
        return alertId;
    }

    public String getSeverity() {
        return severity;
    }

    public String getCode() {
        return code;
    }

    public Instant getRaisedAt() {
        return raisedAt;
    }

    public Instant getAcknowledgedAt() {
        return acknowledgedAt;
    }

    public void acknowledge(Instant acknowledgedAt) {
        this.acknowledgedAt = acknowledgedAt;
    }
}
