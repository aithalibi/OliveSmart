package ma.olivesmart.farm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import ma.olivesmart.common.domain.agro.SoilTexture;
import ma.olivesmart.common.domain.agro.SoilWaterCapacity;
import ma.olivesmart.common.domain.exception.DomainException;

import java.time.Instant;
import java.util.UUID;

/**
 * Profil agronomique d'une parcelle : reserve utile, coefficient cultural et
 * parametres du modele cible.
 *
 * <p>Le TAW suit les bornes imposees par {@link SoilWaterCapacity} ; {@code dEtoileMm}
 * et {@code eta} reprennent la formule du rapport de recherche
 * {@code y = (1/eta) * max(0, Dr + sum(ETc - Pe) - D*)}.</p>
 */
@Entity
@Table(name = "agro_profile")
public class ProfilAgronomique {

    /** Seuil de declenchement du rapport (20 mm). */
    public static final double DEFAULT_D_STAR_MM = 20.0;
    /** Efficience d'application par defaut (0,9). */
    public static final double DEFAULT_ETA = 0.9;

    @Id
    private UUID id;

    @Column(name = "parcel_id", nullable = false)
    private UUID parcelId;

    @Column(name = "taw_mm", nullable = false)
    private double tawMm;

    @Column(name = "root_depth_mm", nullable = false)
    private double rootDepthMm;

    @Enumerated(EnumType.STRING)
    @Column(name = "soil_texture", nullable = false, length = 30)
    private SoilTexture soilTexture;

    @Column(name = "raw_ratio", nullable = false)
    private double rawRatio;

    @Column(nullable = false)
    private double kc;

    @Column(name = "canopy_index")
    private Double indiceCanopee;

    @Column(name = "d_star_mm", nullable = false)
    private double dEtoileMm;

    @Column(nullable = false)
    private double eta;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ProfilAgronomique() {
        // requis par JPA
    }

    public ProfilAgronomique(UUID id, UUID parcelId, SoilWaterCapacity capacity, double kc,
                             Double indiceCanopee, double dEtoileMm, double eta) {
        this.id = id;
        apply(parcelId, capacity, kc, indiceCanopee, dEtoileMm, eta);
        this.updatedAt = Instant.now();
    }

    /** Remplace le profil en conservant les invariants agronomiques. */
    public void update(SoilWaterCapacity capacity, double kc, Double indiceCanopee,
                       double dEtoileMm, double eta) {
        apply(parcelId, capacity, kc, indiceCanopee, dEtoileMm, eta);
        this.updatedAt = Instant.now();
    }

    private void apply(UUID parcelId, SoilWaterCapacity capacity, double kc, Double indiceCanopee,
                       double dEtoileMm, double eta) {
        if (parcelId == null) {
            throw new DomainException("PROFILE_PARCEL_REQUIRED", "Le profil doit etre rattache a une parcelle");
        }
        if (capacity == null) {
            throw new DomainException("PROFILE_SOIL_REQUIRED", "La caracterisation du sol est obligatoire");
        }
        if (!Double.isFinite(kc) || kc <= 0 || kc > 1.3) {
            throw new DomainException("PROFILE_KC_OUT_OF_RANGE", "kc doit etre dans ]0, 1.3]");
        }
        if (!Double.isFinite(eta) || eta <= 0 || eta > 1) {
            throw new DomainException("PROFILE_ETA_INVALID", "eta doit etre dans ]0, 1]");
        }
        if (!Double.isFinite(dEtoileMm) || dEtoileMm < 0) {
            throw new DomainException("PROFILE_D_STAR_INVALID", "D* doit etre positif ou nul");
        }
        this.parcelId = parcelId;
        this.tawMm = capacity.tawMm();
        this.rootDepthMm = capacity.rootDepthMm();
        this.soilTexture = capacity.texture();
        this.rawRatio = SoilWaterCapacity.RAW_RATIO;
        this.kc = kc;
        this.indiceCanopee = indiceCanopee;
        this.dEtoileMm = dEtoileMm;
        this.eta = eta;
    }

    /** Reserve utile reconstruite pour les calculs FAO-56. */
    public SoilWaterCapacity capacity() {
        return new SoilWaterCapacity(tawMm, rootDepthMm, soilTexture);
    }

    public double rawMm() {
        return capacity().rawMm();
    }

    public UUID getId() {
        return id;
    }

    public UUID getParcelId() {
        return parcelId;
    }

    public double getTawMm() {
        return tawMm;
    }

    public double getRootDepthMm() {
        return rootDepthMm;
    }

    public SoilTexture getSoilTexture() {
        return soilTexture;
    }

    public double getRawRatio() {
        return rawRatio;
    }

    public double getKc() {
        return kc;
    }

    public Double getIndiceCanopee() {
        return indiceCanopee;
    }

    public double getDEtoileMm() {
        return dEtoileMm;
    }

    public double getEta() {
        return eta;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
