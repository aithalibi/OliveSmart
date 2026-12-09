package ma.olivesmart.recommendation.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

import ma.olivesmart.common.domain.irrigation.RecommendationMode;
import ma.olivesmart.common.domain.irrigation.Reliability;

/**
 * Recommandation de dose persistee. Les drapeaux de garde-fou sont stockes dans
 * une table fille ordonnee car leur ordre d'application est significatif.
 */
@Entity
@Table(name = "recommendation")
public class Recommendation {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "parcel_id", nullable = false)
    private UUID parcelId;

    @Column(name = "horizon_days", nullable = false)
    private int horizonDays;

    @Column(name = "dose_mm", nullable = false)
    private double doseMm;

    @Column(name = "raw_dose_mm", nullable = false)
    private double rawDoseMm;

    @Column(name = "dose_m3_ha", nullable = false)
    private double doseM3Ha;

    @Column(name = "interval_low_mm", nullable = false)
    private double intervalLowMm;

    @Column(name = "interval_high_mm", nullable = false)
    private double intervalHighMm;

    @Column(name = "rain_sum_mm", nullable = false)
    private double rainSumMm;

    @Column(name = "et0_sum_mm", nullable = false)
    private double et0SumMm;

    @Column(name = "model_code", nullable = false, length = 40)
    private String modelCode;

    @Column(name = "model_version", nullable = false, length = 40)
    private String modelVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 20)
    private RecommendationMode mode;

    @Enumerated(EnumType.STRING)
    @Column(name = "reliability", nullable = false, length = 20)
    private Reliability reliability;

    @Column(name = "degraded", nullable = false)
    private boolean degraded;

    @Column(name = "degraded_reason", length = 200)
    private String degradedReason;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    @ElementCollection
    @CollectionTable(name = "recommendation_flag", joinColumns = @JoinColumn(name = "recommendation_id"))
    @OrderColumn(name = "position")
    @Column(name = "flag", nullable = false, length = 60)
    private List<String> flags;

    protected Recommendation() {
    }

    public Recommendation(UUID id, UUID parcelId, int horizonDays, double doseMm, double rawDoseMm,
                          double intervalLowMm, double intervalHighMm, double rainSumMm, double et0SumMm,
                          String modelCode, String modelVersion, RecommendationMode mode,
                          Reliability reliability, boolean degraded, String degradedReason,
                          Instant issuedAt, List<String> flags) {
        this.id = id;
        this.parcelId = parcelId;
        this.horizonDays = horizonDays;
        this.doseMm = doseMm;
        this.rawDoseMm = rawDoseMm;
        this.doseM3Ha = doseMm * ma.olivesmart.common.domain.irrigation.IrrigationConstants.MM_TO_M3_PER_HA;
        this.intervalLowMm = intervalLowMm;
        this.intervalHighMm = intervalHighMm;
        this.rainSumMm = rainSumMm;
        this.et0SumMm = et0SumMm;
        this.modelCode = modelCode;
        this.modelVersion = modelVersion;
        this.mode = mode;
        this.reliability = reliability;
        this.degraded = degraded;
        this.degradedReason = degradedReason;
        this.issuedAt = issuedAt;
        this.flags = List.copyOf(flags);
    }

    public UUID getId() {
        return id;
    }

    public UUID getParcelId() {
        return parcelId;
    }

    public int getHorizonDays() {
        return horizonDays;
    }

    public double getDoseMm() {
        return doseMm;
    }

    public double getRawDoseMm() {
        return rawDoseMm;
    }

    public double getDoseM3Ha() {
        return doseM3Ha;
    }

    public double getIntervalLowMm() {
        return intervalLowMm;
    }

    public double getIntervalHighMm() {
        return intervalHighMm;
    }

    public double getRainSumMm() {
        return rainSumMm;
    }

    public double getEt0SumMm() {
        return et0SumMm;
    }

    public String getModelCode() {
        return modelCode;
    }

    public String getModelVersion() {
        return modelVersion;
    }

    public RecommendationMode getMode() {
        return mode;
    }

    public Reliability getReliability() {
        return reliability;
    }

    public boolean isDegraded() {
        return degraded;
    }

    public String getDegradedReason() {
        return degradedReason;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public List<String> getFlags() {
        return flags == null ? List.of() : List.copyOf(flags);
    }
}
