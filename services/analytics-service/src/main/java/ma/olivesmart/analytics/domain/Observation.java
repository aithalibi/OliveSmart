package ma.olivesmart.analytics.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Observation persistee : dose reellement appliquee face a la dose predite.
 *
 * <p>Cette table constitue la source des indicateurs de qualite, de la courbe de
 * couverture et du test de derive. Elle reste alimentee meme quand la prediction
 * provient du repli degrade.</p>
 */
@Entity
@Table(name = "observation")
public class Observation {

    @Id
    private UUID id;

    @Column(name = "parcel_id", nullable = false)
    private UUID parcelId;

    @Column(name = "day", nullable = false)
    private LocalDate day;

    @Column(name = "observed_mm", nullable = false)
    private double observedMm;

    @Column(name = "predicted_mm", nullable = false)
    private double predictedMm;

    @Column(name = "interval_low_mm", nullable = false)
    private double intervalLowMm;

    @Column(name = "interval_high_mm", nullable = false)
    private double intervalHighMm;

    @Column(name = "model_code", nullable = false, length = 64)
    private String modeleCode;

    @Column(name = "model_version", nullable = false, length = 32)
    private String modeleVersion;

    @Column(name = "reference", nullable = false)
    private boolean reference;

    @Column(name = "recorded_at", nullable = false)
    private Instant enregistreeLe;

    protected Observation() {
    }

    public Observation(UUID id, UUID parcelId, LocalDate day, double observedMm,
                       double predictedMm, double intervalLowMm, double intervalHighMm,
                       String modeleCode, String modeleVersion) {
        this.id = id;
        this.parcelId = parcelId;
        this.day = day;
        this.observedMm = observedMm;
        this.predictedMm = predictedMm;
        this.intervalLowMm = intervalLowMm;
        this.intervalHighMm = intervalHighMm;
        this.modeleCode = modeleCode;
        this.modeleVersion = modeleVersion;
        this.reference = false;
        this.enregistreeLe = Instant.now();
    }

    /** Bascule l'observation dans la fenetre de reference du test de derive. */
    public void marquerReference() {
        this.reference = true;
    }

    /** Projection vers la paire utilisee par les calculs. */
    public PaireObservation toPaire() {
        return new PaireObservation(parcelId, observedMm, predictedMm, intervalLowMm,
                intervalHighMm, day);
    }

    /** Residu signe, entree du test de derive. */
    public double residualMm() {
        return observedMm - predictedMm;
    }

    public UUID getId() {
        return id;
    }

    public UUID getParcelId() {
        return parcelId;
    }

    public LocalDate getDay() {
        return day;
    }

    public double getObservedMm() {
        return observedMm;
    }

    public double getPredictedMm() {
        return predictedMm;
    }

    public double getIntervalLowMm() {
        return intervalLowMm;
    }

    public double getIntervalHighMm() {
        return intervalHighMm;
    }

    public String getModeleCode() {
        return modeleCode;
    }

    public String getModeleVersion() {
        return modeleVersion;
    }

    public boolean isReference() {
        return reference;
    }

    public Instant getEnregistreeLe() {
        return enregistreeLe;
    }
}
