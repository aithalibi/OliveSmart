package ma.olivesmart.report.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Ligne du journal d'irrigation, alimentee par les recommandations emises. */
@Entity
@Table(name = "irrigation_log")
public class IrrigationLogEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "parcel_id", nullable = false)
    private UUID parcelId;

    @Column(name = "recommendation_id", nullable = false)
    private UUID recommendationId;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    @Column(name = "horizon_days", nullable = false)
    private int horizonDays;

    @Column(name = "dose_mm", nullable = false, columnDefinition = "double precision")
    private double doseMm;

    @Column(name = "dose_m3_ha", nullable = false, columnDefinition = "double precision")
    private double doseM3Ha;

    @Column(name = "model_code", length = 40)
    private String modelCode;

    @Column(name = "model_version", length = 40)
    private String modelVersion;

    @Column(name = "reliability", length = 20)
    private String reliability;

    protected IrrigationLogEntry() {
        // requis par JPA
    }

    public IrrigationLogEntry(UUID parcelId, UUID recommendationId, Instant issuedAt, int horizonDays,
                              double doseMm, double doseM3Ha, String modelCode, String modelVersion,
                              String reliability) {
        this.parcelId = parcelId;
        this.recommendationId = recommendationId;
        this.issuedAt = issuedAt;
        this.horizonDays = horizonDays;
        this.doseMm = doseMm;
        this.doseM3Ha = doseM3Ha;
        this.modelCode = modelCode;
        this.modelVersion = modelVersion;
        this.reliability = reliability;
    }

    public Long getId() {
        return id;
    }

    public UUID getParcelId() {
        return parcelId;
    }

    public UUID getRecommendationId() {
        return recommendationId;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public int getHorizonDays() {
        return horizonDays;
    }

    public double getDoseMm() {
        return doseMm;
    }

    public double getDoseM3Ha() {
        return doseM3Ha;
    }

    public String getModelCode() {
        return modelCode;
    }

    public String getModelVersion() {
        return modelVersion;
    }

    public String getReliability() {
        return reliability;
    }
}
