package ma.olivesmart.farm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Releve meteorologique journalier.
 *
 * <p>Une station peut servir plusieurs parcelles ({@code parcelId} nul) ou etre
 * rattachee a une parcelle precise. Le MVP n'exploite qu'une station virtuelle
 * par parcelle ; le modele multi-stations de la plateforme complete reste
 * couvert par la cle {@code (station_id, day)}.</p>
 */
@Entity
@Table(name = "weather_observation")
public class WeatherObservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "station_id", nullable = false, length = 64)
    private String stationId;

    @Column(name = "parcel_id")
    private UUID parcelId;

    @Column(name = "day", nullable = false)
    private LocalDate day;

    @Column(name = "tmean_c")
    private Double tmeanC;

    @Column(name = "tmax_c")
    private Double tmaxC;

    @Column(name = "tmin_c")
    private Double tminC;

    @Column(name = "humidity_pct")
    private Double humidityPct;

    @Column(name = "wind_ms")
    private Double windMs;

    @Column(name = "solar_mj")
    private Double solarMj;

    @Column(name = "rainfall_mm", nullable = false)
    private double rainfallMm;

    @Column(name = "et0_mm")
    private Double et0Mm;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20)
    private MeasureSource source;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected WeatherObservation() {
        // requis par JPA
    }

    public WeatherObservation(String stationId, UUID parcelId, LocalDate day, Double tmaxC,
                              Double tminC, Double humidityPct, Double windMs, Double solarMj,
                              double rainfallMm, Double et0Mm, MeasureSource source) {
        this.stationId = stationId;
        this.parcelId = parcelId;
        this.day = day;
        apply(tmaxC, tminC, humidityPct, windMs, solarMj, rainfallMm, et0Mm, source);
        this.createdAt = Instant.now();
    }

    /** Met a jour le releve en conservant station, parcelle et jour. */
    public void update(Double tmaxC, Double tminC, Double humidityPct, Double windMs,
                       Double solarMj, double rainfallMm, Double et0Mm, MeasureSource source) {
        apply(tmaxC, tminC, humidityPct, windMs, solarMj, rainfallMm, et0Mm, source);
    }

    private void apply(Double tmaxC, Double tminC, Double humidityPct, Double windMs,
                       Double solarMj, double rainfallMm, Double et0Mm, MeasureSource source) {
        this.tmaxC = tmaxC;
        this.tminC = tminC;
        this.tmeanC = tmaxC == null || tminC == null ? null : (tmaxC + tminC) / 2.0;
        this.humidityPct = humidityPct;
        this.windMs = windMs;
        this.solarMj = solarMj;
        this.rainfallMm = rainfallMm;
        this.et0Mm = et0Mm;
        this.source = source == null ? MeasureSource.MANUAL : source;
    }

    public Long getId() {
        return id;
    }

    public String getStationId() {
        return stationId;
    }

    public UUID getParcelId() {
        return parcelId;
    }

    public LocalDate getDay() {
        return day;
    }

    public Double getTmeanC() {
        return tmeanC;
    }

    public Double getTmaxC() {
        return tmaxC;
    }

    public Double getTminC() {
        return tminC;
    }

    public Double getHumidityPct() {
        return humidityPct;
    }

    public Double getWindMs() {
        return windMs;
    }

    public Double getSolarMj() {
        return solarMj;
    }

    public double getRainfallMm() {
        return rainfallMm;
    }

    public Double getEt0Mm() {
        return et0Mm;
    }

    public MeasureSource getSource() {
        return source;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
