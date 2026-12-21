package ma.olivesmart.irrigation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import ma.olivesmart.common.domain.exception.DomainException;

import java.time.Instant;
import java.util.UUID;

/** Irrigation declaree appliquee par l'exploitant sur une parcelle. */
@Entity
@Table(name = "irrigation_appliquee")
public class IrrigationAppliqueeEntity {

    @Id
    private UUID id;

    @Column(name = "parcel_id", nullable = false)
    private UUID parcelId;

    @Column(name = "recommandation_id")
    private UUID recommandationId;

    @Column(name = "debut", nullable = false)
    private Instant debut;

    @Column(name = "duree_min", nullable = false)
    private int dureeMin;

    @Column(name = "debit_m3h", nullable = false)
    private double debitM3h;

    @Column(name = "surface_ha", nullable = false)
    private double surfaceHa;

    @Column(name = "volume_m3", nullable = false)
    private double volumeM3;

    @Column(name = "mm_equivalent", nullable = false)
    private double mmEquivalent;

    @Column(name = "declaree_par")
    private UUID declareePar;

    @Column(name = "declaree_le", nullable = false)
    private Instant declareeLe;

    protected IrrigationAppliqueeEntity() {
        // requis par JPA
    }

    public IrrigationAppliqueeEntity(UUID id, UUID parcelId, UUID recommandationId, Instant debut,
                                     int dureeMin, double debitM3h, double surfaceHa, UUID declareePar) {
        if (parcelId == null) {
            throw new DomainException("IRRIGATION_PARCEL_REQUISE", "La parcelle est obligatoire");
        }
        if (dureeMin <= 0) {
            throw new DomainException("IRRIGATION_DUREE_INVALIDE",
                    "La duree doit etre strictement positive");
        }
        if (!Double.isFinite(debitM3h) || debitM3h <= 0) {
            throw new DomainException("IRRIGATION_DEBIT_INVALIDE",
                    "Le debit doit etre strictement positif");
        }
        if (!Double.isFinite(surfaceHa) || surfaceHa <= 0) {
            throw new DomainException("IRRIGATION_SURFACE_INVALIDE",
                    "La surface de la parcelle doit etre strictement positive");
        }
        this.id = id;
        this.parcelId = parcelId;
        this.recommandationId = recommandationId;
        this.debut = debut == null ? Instant.now() : debut;
        this.dureeMin = dureeMin;
        this.debitM3h = debitM3h;
        this.surfaceHa = surfaceHa;
        this.volumeM3 = debitM3h * dureeMin / 60.0;
        // 1 mm sur 1 ha equivaut a 10 m3.
        this.mmEquivalent = volumeM3 / (surfaceHa * ma.olivesmart.common.domain.irrigation.IrrigationConstants.MM_TO_M3_PER_HA);
        this.declareePar = declareePar;
        this.declareeLe = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getParcelId() {
        return parcelId;
    }

    public UUID getRecommandationId() {
        return recommandationId;
    }

    public Instant getDebut() {
        return debut;
    }

    public int getDureeMin() {
        return dureeMin;
    }

    public double getDebitM3h() {
        return debitM3h;
    }

    public double getSurfaceHa() {
        return surfaceHa;
    }

    public double getVolumeM3() {
        return volumeM3;
    }

    public double getMmEquivalent() {
        return mmEquivalent;
    }

    public UUID getDeclareePar() {
        return declareePar;
    }

    public Instant getDeclareeLe() {
        return declareeLe;
    }
}
