package ma.olivesmart.farm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import ma.olivesmart.common.domain.exception.DomainException;

import java.time.Instant;
import java.util.UUID;

/**
 * Sonde d'humidite du sol installee sur une parcelle.
 *
 * <p>Le couple {@code (parcelId, serial)} identifie une sonde physique : le
 * numero de serie est unique pour empecher un doublon apres remplacement.</p>
 */
@Entity
@Table(name = "sensor")
public class Sensor {

    @Id
    private UUID id;

    @Column(name = "parcel_id", nullable = false)
    private UUID parcelId;

    @Column(nullable = false, unique = true, length = 64)
    private String serial;

    @Column(nullable = false, length = 30)
    private String type;

    @Column(name = "depth_cm", nullable = false)
    private int depthCm;

    @Column(name = "installed_at", nullable = false)
    private Instant installedAt;

    @Column(nullable = false)
    private boolean active;

    protected Sensor() {
        // requis par JPA
    }

    public Sensor(UUID id, UUID parcelId, String serial, String type, int depthCm) {
        if (parcelId == null) {
            throw new DomainException("SENSOR_PARCEL_REQUIRED", "La sonde doit etre rattachee a une parcelle");
        }
        if (serial == null || serial.isBlank()) {
            throw new DomainException("SENSOR_SERIAL_REQUIRED", "Le numero de serie est obligatoire");
        }
        if (depthCm <= 0 || depthCm > 200) {
            throw new DomainException("SENSOR_DEPTH_INVALID", "La profondeur doit etre dans ]0, 200] cm");
        }
        this.id = id;
        this.parcelId = parcelId;
        this.serial = serial.trim();
        this.type = type == null || type.isBlank() ? "CAPACITIVE" : type.trim();
        this.depthCm = depthCm;
        this.installedAt = Instant.now();
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    public UUID getId() {
        return id;
    }

    public UUID getParcelId() {
        return parcelId;
    }

    public String getSerial() {
        return serial;
    }

    public String getType() {
        return type;
    }

    public int getDepthCm() {
        return depthCm;
    }

    public Instant getInstalledAt() {
        return installedAt;
    }

    public boolean isActive() {
        return active;
    }
}
