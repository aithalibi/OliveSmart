package ma.olivesmart.irrigation.infrastructure;

import java.time.Instant;
import java.util.UUID;

/**
 * Instantane des sondes d'une parcelle.
 *
 * @param meanHumidityPct humidite moyenne (%), null si aucune mesure exploitable
 * @param measuredAt      horodatage de la derniere mesure, null si aucune
 * @param sensorId        sonde a l'origine de la mesure, null si aucune
 */
public record ProbeSnapshot(Double meanHumidityPct, Instant measuredAt, UUID sensorId) {

    /** Aucune mesure exploitable : la sonde est consideree perimee. */
    public static ProbeSnapshot unavailable() {
        return new ProbeSnapshot(null, null, null);
    }

    public static ProbeSnapshot fresh(double humidityPct, Instant measuredAt, UUID sensorId) {
        return new ProbeSnapshot(humidityPct, measuredAt, sensorId);
    }

    /** Age du dernier releve en jours, {@code Long.MAX_VALUE} si aucun releve. */
    public long ageDays(Instant reference) {
        if (measuredAt == null) {
            return Long.MAX_VALUE;
        }
        return Math.max(0L, java.time.temporal.ChronoUnit.DAYS.between(measuredAt, reference));
    }

    /** Vrai si aucun releve ou s'il depasse l'age maximal autorise. */
    public boolean stale(Instant reference, int maxAgeDays) {
        return ageDays(reference) > maxAgeDays;
    }
}
