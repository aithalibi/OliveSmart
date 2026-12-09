package ma.olivesmart.forecast.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Prevision journaliere d'une parcelle. Un enregistrement par couple
 * (parcelle, jour) : le stockage est un upsert sur cette cle.
 */
@Entity
@Table(name = "daily_forecast")
public class DailyForecast {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "parcel_id", nullable = false)
    private UUID parcelId;

    @Column(nullable = false)
    private LocalDate day;

    @Column(name = "tmin_c", nullable = false)
    private double tminC;

    @Column(name = "tmax_c", nullable = false)
    private double tmaxC;

    @Column(name = "humidity_pct", nullable = false)
    private double humidityPct;

    @Column(name = "wind_ms", nullable = false)
    private double windMs;

    @Column(name = "solar_mj", nullable = false)
    private double solarMj;

    @Column(name = "rain_mm", nullable = false)
    private double rainMm;

    @Column(name = "et0_mm", nullable = false)
    private double et0Mm;

    protected DailyForecast() {
        // requis par JPA
    }

    public DailyForecast(UUID parcelId, LocalDate day, double tminC, double tmaxC, double humidityPct,
                         double windMs, double solarMj, double rainMm, double et0Mm) {
        this.parcelId = parcelId;
        this.day = day;
        this.tminC = tminC;
        this.tmaxC = tmaxC;
        this.humidityPct = humidityPct;
        this.windMs = windMs;
        this.solarMj = solarMj;
        this.rainMm = rainMm;
        this.et0Mm = et0Mm;
    }

    /** Copie les valeurs journalieres d'un point calcule sur l'entite decrite par ce point. */
    public void updateFrom(DailyForecastPoint point) {
        this.tminC = point.tminC();
        this.tmaxC = point.tmaxC();
        this.humidityPct = point.humidityPct();
        this.windMs = point.windMs();
        this.solarMj = point.solarMj();
        this.rainMm = point.rainMm();
        this.et0Mm = point.et0Mm();
    }

    public Long getId() {
        return id;
    }

    public UUID getParcelId() {
        return parcelId;
    }

    public LocalDate getDay() {
        return day;
    }

    public double getTminC() {
        return tminC;
    }

    public double getTmaxC() {
        return tmaxC;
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

    public double getRainMm() {
        return rainMm;
    }

    public double getEt0Mm() {
        return et0Mm;
    }
}
