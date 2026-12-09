package ma.olivesmart.monitoring.domain;

import java.time.Instant;

/**
 * Horodatages des dernieres donnees recues pour une parcelle.
 *
 * <p>Chaque champ peut etre nul : une absence signifie "jamais vu". Les valeurs
 * sont volontairement conservees telles quelles, la fraicheur est calculee par
 * le {@link CoverageTracker} a l'instant demande.</p>
 */
public record CoverageState(Instant lastSensorReadingAt, Instant lastWeatherAt) {

    public static final CoverageState UNKNOWN = new CoverageState(null, null);

    public CoverageState withSensorReading(Instant at) {
        return new CoverageState(at, lastWeatherAt);
    }

    public CoverageState withWeather(Instant at) {
        return new CoverageState(lastSensorReadingAt, at);
    }
}
