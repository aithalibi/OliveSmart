package ma.olivesmart.farm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import ma.olivesmart.common.domain.exception.DomainException;

import java.time.Instant;
import java.util.UUID;

/**
 * Parcelle oleicole : localisation et rattachement.
 *
 * <p>Les valeurs hydriques (TAW, profondeur racinaire, Kc) vivent dans
 * {@link ProfilAgronomique} ; la parcelle ne conserve que ce qui permet de la
 * localiser et de la rattacher a une exploitation.</p>
 */
@Entity
@Table(name = "parcel")
public class Parcel {

    @Id
    private UUID id;

    @Column(name = "farm_id", nullable = false)
    private UUID farmId;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "area_ha", nullable = false)
    private double areaHa;

    @Column(length = 30)
    private String variety;

    private Double latitude;

    private Double longitude;

    @Column(name = "altitude_m")
    private Integer altitudeM;

    @Column(name = "boundary_wkt", columnDefinition = "text")
    private String boundaryWkt;

    @Column(name = "weather_zone_id")
    private UUID weatherZoneId;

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

    public Parcel(UUID id, UUID farmId, UUID ownerId, String name, double areaHa, String variety,
                  Double latitude, Double longitude, Integer altitudeM, String boundaryWkt) {
        this.id = id;
        apply(farmId, ownerId, name, areaHa, variety, latitude, longitude, altitudeM, boundaryWkt);
        this.status = ParcelStatus.ACTIVE;
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Met a jour les caracteristiques geographiques de la parcelle. */
    public void update(String name, double areaHa, String variety, Double latitude,
                       Double longitude, Integer altitudeM, String boundaryWkt) {
        if (status == ParcelStatus.ARCHIVED) {
            throw new DomainException("PARCEL_ARCHIVED", "Une parcelle archivee ne peut plus etre modifiee");
        }
        apply(farmId, ownerId, name, areaHa, variety, latitude, longitude, altitudeM, boundaryWkt);
        this.updatedAt = Instant.now();
    }

    /** Archive logiquement la parcelle ; l'operation est idempotente. */
    public void archive() {
        if (status != ParcelStatus.ARCHIVED) {
            this.status = ParcelStatus.ARCHIVED;
            this.updatedAt = Instant.now();
        }
    }

    /** Rattache la parcelle a une zone meteo ; operation idempotente. */
    public void attachToZone(UUID zoneId) {
        if (zoneId != null && !zoneId.equals(this.weatherZoneId)) {
            this.weatherZoneId = zoneId;
            this.updatedAt = Instant.now();
        }
    }

    public boolean isArchived() {
        return status == ParcelStatus.ARCHIVED;
    }

    private void apply(UUID farmId, UUID ownerId, String name, double areaHa, String variety,
                       Double latitude, Double longitude, Integer altitudeM, String boundaryWkt) {
        if (farmId == null) {
            throw new DomainException("PARCEL_FARM_REQUIRED", "La parcelle doit appartenir a une exploitation");
        }
        if (ownerId == null) {
            throw new DomainException("PARCEL_OWNER_REQUIRED", "Le proprietaire de la parcelle est obligatoire");
        }
        if (name == null || name.isBlank()) {
            throw new DomainException("PARCEL_NAME_REQUIRED", "Le nom de la parcelle est obligatoire");
        }
        if (!Double.isFinite(areaHa) || areaHa <= 0) {
            throw new DomainException("PARCEL_AREA_INVALID", "La superficie doit etre strictement positive");
        }
        if (latitude != null && (latitude < -90 || latitude > 90)) {
            throw new DomainException("PARCEL_LATITUDE_INVALID", "La latitude doit etre dans [-90, 90]");
        }
        if (longitude != null && (longitude < -180 || longitude > 180)) {
            throw new DomainException("PARCEL_LONGITUDE_INVALID", "La longitude doit etre dans [-180, 180]");
        }
        this.farmId = farmId;
        this.ownerId = ownerId;
        this.name = name.trim();
        this.areaHa = areaHa;
        this.variety = variety;
        this.latitude = latitude;
        this.longitude = longitude;
        this.altitudeM = altitudeM;
        this.boundaryWkt = boundaryWkt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getFarmId() {
        return farmId;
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

    public String getVariety() {
        return variety;
    }

    public Double getLatitude() {
        return latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public Integer getAltitudeM() {
        return altitudeM;
    }

    public String getBoundaryWkt() {
        return boundaryWkt;
    }

    public UUID getWeatherZoneId() {
        return weatherZoneId;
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
