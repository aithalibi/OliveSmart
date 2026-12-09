package ma.olivesmart.weather.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.time.LocalDate;

/** Observation meteo journaliere persistee pour une station et un jour donnes. */
@Entity
@Table(name = "weather_observation",
        uniqueConstraints = @UniqueConstraint(name = "uq_weather_station_day", columnNames = {"station_id", "day"}))
public class WeatherObservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "station_id", nullable = false, length = 40)
    private String stationId;

    @Column(name = "day", nullable = false)
    private LocalDate day;

    @Column(name = "tmean_c", nullable = false)
    private double tmeanC;

    @Column(name = "tmax_c", nullable = false)
    private double tmaxC;

    @Column(name = "tmin_c", nullable = false)
    private double tminC;

    @Column(name = "humidity_pct", nullable = false)
    private double humidityPct;

    @Column(name = "wind_ms", nullable = false)
    private double windMs;

    @Column(name = "solar_mj", nullable = false)
    private double solarMj;

    @Column(name = "rainfall_mm", nullable = false)
    private double rainfallMm;

    @Column(name = "lat", nullable = false)
    private double lat;

    @Column(name = "lon", nullable = false)
    private double lon;

    @Column(name = "elevation_m", nullable = false)
    private double elevationM;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected WeatherObservation() {
        // requis par JPA
    }

    public WeatherObservation(String stationId, LocalDate day, double tmeanC, double tmaxC, double tminC,
                              double humidityPct, double windMs, double solarMj, double rainfallMm,
                              double lat, double lon, double elevationM) {
        this.stationId = stationId;
        this.day = day;
        this.createdAt = Instant.now();
        update(tmeanC, tmaxC, tminC, humidityPct, windMs, solarMj, rainfallMm, lat, lon, elevationM);
    }

    /** Met a jour les mesures d'une observation existante (re-ingenierie du meme jour). */
    public void update(double tmeanC, double tmaxC, double tminC, double humidityPct, double windMs,
                       double solarMj, double rainfallMm, double lat, double lon, double elevationM) {
        this.tmeanC = tmeanC;
        this.tmaxC = tmaxC;
        this.tminC = tminC;
        this.humidityPct = humidityPct;
        this.windMs = windMs;
        this.solarMj = solarMj;
        this.rainfallMm = rainfallMm;
        this.lat = lat;
        this.lon = lon;
        this.elevationM = elevationM;
    }

    /** Projection vers la synthese journaliere utilisee pour le calcul ET0. */
    public DailyWeather toDailyWeather() {
        return new DailyWeather(day, tmeanC, tmaxC, tminC, humidityPct, windMs, solarMj, rainfallMm);
    }

    public Long getId() {
        return id;
    }

    public String getStationId() {
        return stationId;
    }

    public LocalDate getDay() {
        return day;
    }

    public double getTmeanC() {
        return tmeanC;
    }

    public double getTmaxC() {
        return tmaxC;
    }

    public double getTminC() {
        return tminC;
    }

    public double getHumidityPct() {
        return humidityPct;
    }

    public double getWindMs() {
        return windMs;
    }

    public double getSolarMj() {
        return solarMj;
    }

    public double getRainfallMm() {
        return rainfallMm;
    }

    public double getLat() {
        return lat;
    }

    public double getLon() {
        return lon;
    }

    public double getElevationM() {
        return elevationM;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
