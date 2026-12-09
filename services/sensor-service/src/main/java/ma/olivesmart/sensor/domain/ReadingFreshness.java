package ma.olivesmart.sensor.domain;

import ma.olivesmart.common.domain.exception.DomainException;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Decision de fraicheur d'un releve, isolee du framework pour etre testable sans base.
 *
 * <p>Une sonde est perimee lorsque l'age du releve depasse strictement la duree
 * maximale autorisee : exactement a la borne, elle est encore consideree fraiche.</p>
 */
public record ReadingFreshness(LocalDateTime measuredAt, LocalDateTime now, int maxAgeDays) {

    public static final double MIN_HUMIDITY_PCT = 0.0;
    public static final double MAX_HUMIDITY_PCT = 100.0;

    public ReadingFreshness {
        if (maxAgeDays < 0) {
            throw new IllegalArgumentException("maxAgeDays doit etre positif ou nul");
        }
    }

    public static ReadingFreshness of(LocalDateTime measuredAt, LocalDateTime now, int maxAgeDays) {
        return new ReadingFreshness(measuredAt, now, maxAgeDays);
    }

    public boolean hasReading() {
        return measuredAt != null;
    }

    /** Un releve absent est toujours considere comme perime. */
    public boolean isStale() {
        if (measuredAt == null) {
            return true;
        }
        return Duration.between(measuredAt, now).compareTo(Duration.ofDays(maxAgeDays)) > 0;
    }

    public boolean isFresh() {
        return !isStale();
    }

    /** Age en heures, arrondi au superieur ; 0 si le releve est absent. */
    public long ageHours() {
        if (measuredAt == null) {
            return 0L;
        }
        long minutes = Math.max(0L, Duration.between(measuredAt, now).toMinutes());
        return (minutes + 59L) / 60L;
    }

    public static void validateHumidity(double humidityPct) {
        if (humidityPct < MIN_HUMIDITY_PCT || humidityPct > MAX_HUMIDITY_PCT) {
            throw new DomainException("SENSOR_HUMIDITY_OUT_OF_RANGE",
                    "L'humidite doit etre comprise entre 0 et 100 %, valeur recue : " + humidityPct);
        }
    }
}
