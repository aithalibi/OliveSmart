package ma.olivesmart.farm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import ma.olivesmart.common.domain.exception.DomainException;

import java.time.Instant;
import java.util.UUID;

/**
 * Releve d'une sonde d'humidite.
 *
 * <p>{@code parcelId} est duplique depuis la sonde pour permettre les requetes de
 * fraicheur par parcelle sans jointure.</p>
 */
@Entity
@Table(name = "sensor_reading")
public class SensorReading {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sensor_id", nullable = false)
    private UUID sensorId;

    @Column(name = "parcel_id", nullable = false)
    private UUID parcelId;

    @Column(name = "measured_at", nullable = false)
    private Instant measuredAt;

    @Column(name = "humidity_pct", nullable = false)
    private double humidityPct;

    @Column(name = "temperature_c")
    private Double temperatureC;

    protected SensorReading() {
        // requis par JPA
    }

    public SensorReading(UUID sensorId, UUID parcelId, Instant measuredAt, double humidityPct,
                         Double temperatureC) {
        if (!Double.isFinite(humidityPct) || humidityPct < 0 || humidityPct > 100) {
            throw new DomainException("READING_HUMIDITY_INVALID",
                    "L'humidite doit etre un pourcentage dans [0, 100]");
        }
        this.sensorId = sensorId;
        this.parcelId = parcelId;
        this.measuredAt = measuredAt == null ? Instant.now() : measuredAt;
        this.humidityPct = humidityPct;
        this.temperatureC = temperatureC;
    }

    public Long getId() {
        return id;
    }

    public UUID getSensorId() {
        return sensorId;
    }

    public UUID getParcelId() {
        return parcelId;
    }

    public Instant getMeasuredAt() {
        return measuredAt;
    }

    public double getHumidityPct() {
        return humidityPct;
    }

    public Double getTemperatureC() {
        return temperatureC;
    }
}
