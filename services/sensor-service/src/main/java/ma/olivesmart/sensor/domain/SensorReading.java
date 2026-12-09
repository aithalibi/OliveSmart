package ma.olivesmart.sensor.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Releve horodate d'une sonde : humidite du sol et, si disponible, temperature. */
@Entity
@Table(name = "sensor_reading", indexes = {
        @Index(name = "idx_reading_sensor_measured", columnList = "sensor_id, measured_at")
})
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

    public SensorReading(UUID sensorId, UUID parcelId, Instant measuredAt, double humidityPct, Double temperatureC) {
        this.sensorId = sensorId;
        this.parcelId = parcelId;
        this.measuredAt = measuredAt;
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
