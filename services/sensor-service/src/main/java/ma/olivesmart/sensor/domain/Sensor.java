package ma.olivesmart.sensor.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Sonde d'humidite installee sur une parcelle, a une profondeur donnee. */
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
    private boolean active = true;

    protected Sensor() {
        // requis par JPA
    }

    public Sensor(UUID id, UUID parcelId, String serial, String type, int depthCm) {
        this.id = id;
        this.parcelId = parcelId;
        this.serial = serial;
        this.type = type;
        this.depthCm = depthCm;
        this.installedAt = Instant.now();
        this.active = true;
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

    public void deactivate() {
        this.active = false;
    }
}
