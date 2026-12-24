package ma.olivesmart.farm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Prevision journaliere rattachee a une parcelle.
 *
 * <p>Le MVP ne dispose pas de fournisseur meteo : les lignes sont produites par
 * {@link ma.olivesmart.farm.application.ClimatologicalForecastProvider} et
 * portent {@code source = ESTIMATED}. Les valeurs restent deterministes par
 * parcelle et par jour, ce qui rend les demonstrations reproductibles.</p>
 */
@Entity
@Table(name = "daily_forecast")
public class DailyForecast {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "parcel_id", nullable = false)
    private UUID parcelId;

    @Column(name = "day", nullable = false)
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

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MeasureSource source;

    protected DailyForecast() {
        // requis par JPA
    }

    public DailyForecast(UUID parcelId, LocalDate day, double tminC, double tmaxC,
                         double humidityPct, double windMs, double solarMj, double rainMm,
                         double et0Mm, MeasureSource source) {
        this.parcelId = parcelId;
        this.day = day;
        this.tminC = tminC;
        this.tmaxC = tmaxC;
        this.humidityPct = humidityPct;
        this.windMs = windMs;
        this.solarMj = solarMj;
        this.rainMm = rainMm;
        this.et0Mm = et0Mm;
        this.source = source == null ? MeasureSource.ESTIMATED : source;
    }

    /** Remplace les valeurs d'une prevision deja persistee pour le meme jour. */
    public DailyForecast replaceWith(UUID parcelId, LocalDate day, double tminC, double tmaxC,
                                     double humidityPct, double windMs, double solarMj,
                                     double rainMm, double et0Mm, MeasureSource source) {
        this.parcelId = parcelId;
        this.day = day;
        this.tminC = tminC;
        this.tmaxC = tmaxC;
        this.humidityPct = humidityPct;
        this.windMs = windMs;
        this.solarMj = solarMj;
        this.rainMm = rainMm;
        this.et0Mm = et0Mm;
        this.source = source == null ? MeasureSource.ESTIMATED : source;
        return this;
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

    public MeasureSource getSource() {
        return source;
    }
}
