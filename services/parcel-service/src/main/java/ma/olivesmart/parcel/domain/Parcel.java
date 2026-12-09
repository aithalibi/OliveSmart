package ma.olivesmart.parcel.domain;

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
 * Parcelle oleicole et son profil hydrique.
 *
 * <p>Le TAW et la profondeur racinaire sont toujours derives d'un
 * {@link SoilWaterCapacity} valide : la reserve utile reste donc dans les bornes
 * imposees par le plan d'implementation. Le RAW n'est jamais stocke, il est
 * recalcule a la demande.</p>
 */
@Entity
@Table(name = "parcel")
public class Parcel {

    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "area_ha", nullable = false)
    private double areaHa;

    @Column(name = "soil_texture", nullable = false, length = 30)
    @Enumerated(EnumType.STRING)
    private SoilTexture soilTexture;

    @Column(name = "taw_mm", nullable = false)
    private double tawMm;

    @Column(name = "root_depth_mm", nullable = false)
    private double rootDepthMm;

    @Column(name = "boundary_wkt", columnDefinition = "text")
    private String boundaryWkt;

    @Column(nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private ParcelStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Parcel() {
        // requis par JPA
    }

    public Parcel(UUID id, UUID ownerId, String name, double areaHa, SoilWaterCapacity capacity,
                  String boundaryWkt) {
        this.id = id;
        applyProfile(ownerId, name, areaHa, capacity, boundaryWkt);
        this.status = ParcelStatus.ACTIVE;
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Met a jour les caracteristiques agronomiques en verifiant les invariants du sol. */
    public void update(String name, double areaHa, SoilWaterCapacity capacity, String boundaryWkt) {
        if (status == ParcelStatus.ARCHIVED) {
            throw new DomainException("PARCEL_ARCHIVED", "Une parcelle archivee ne peut plus etre modifiee");
        }
        applyProfile(ownerId, name, areaHa, capacity, boundaryWkt);
        this.updatedAt = Instant.now();
    }

    /** Archive logiquement la parcelle ; l'operation est idempotente. */
    public void archive() {
        if (status != ParcelStatus.ARCHIVED) {
            this.status = ParcelStatus.ARCHIVED;
            this.updatedAt = Instant.now();
        }
    }

    /** Reserve facilement utilisable, derivee du TAW courant. */
    public double rawMm() {
        return capacity().rawMm();
    }

    /** Reconstitution du profil hydrique a partir des valeurs persistees. */
    public SoilWaterCapacity capacity() {
        return new SoilWaterCapacity(tawMm, rootDepthMm, soilTexture);
    }

    private void applyProfile(UUID ownerId, String name, double areaHa, SoilWaterCapacity capacity,
                              String boundaryWkt) {
        if (ownerId == null) {
            throw new DomainException("PARCEL_OWNER_REQUIRED", "Le proprietaire de la parcelle est obligatoire");
        }
        if (name == null || name.isBlank()) {
            throw new DomainException("PARCEL_NAME_REQUIRED", "Le nom de la parcelle est obligatoire");
        }
        if (!Double.isFinite(areaHa) || areaHa <= 0) {
            throw new DomainException("PARCEL_AREA_INVALID", "La superficie doit etre strictement positive");
        }
        if (capacity == null) {
            throw new DomainException("PARCEL_SOIL_REQUIRED", "La caracterisation du sol est obligatoire");
        }
        this.ownerId = ownerId;
        this.name = name.trim();
        this.areaHa = areaHa;
        this.soilTexture = capacity.texture();
        this.tawMm = capacity.tawMm();
        this.rootDepthMm = capacity.rootDepthMm();
        this.boundaryWkt = boundaryWkt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getName() {
        return name;
    }

    public double getAreaHa() {
        return areaHa;
    }

    public SoilTexture getSoilTexture() {
        return soilTexture;
    }

    public double getTawMm() {
        return tawMm;
    }

    public double getRootDepthMm() {
        return rootDepthMm;
    }

    public String getBoundaryWkt() {
        return boundaryWkt;
    }

    public ParcelStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
