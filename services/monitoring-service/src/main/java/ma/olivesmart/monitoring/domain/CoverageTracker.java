package ma.olivesmart.monitoring.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

/**
 * Suivi en memoire de la fraicheur des donnees par parcelle.
 *
 * <p>Le service de supervision ne connait pas les bases des autres services : il
 * ne s'appuie que sur les evenements recus pour savoir si une parcelle est encore
 * couverte par des mesures de capteurs et par la meteo.</p>
 *
 * <p>Le temps est toujours fourni en argument afin que le comportement reste
 * deterministe et testable sans horloge systeme.</p>
 */
public class CoverageTracker {

    private final Duration sensorTtl;
    private final Duration weatherTtl;
    private final Map<UUID, CoverageState> states = new ConcurrentHashMap<>();

    public CoverageTracker(Duration sensorTtl, Duration weatherTtl) {
        this.sensorTtl = sensorTtl;
        this.weatherTtl = weatherTtl;
    }

    public void recordSensorReading(UUID parcelId, Instant at) {
        merge(parcelId, state -> state.withSensorReading(at));
    }

    public void recordWeather(UUID parcelId, Instant at) {
        merge(parcelId, state -> state.withWeather(at));
    }

    /** Etat brut des horodatages, vide si la parcelle n'a jamais ete vue. */
    public Optional<CoverageState> state(UUID parcelId) {
        return Optional.ofNullable(states.get(parcelId));
    }

    /** Marque la parcelle comme non couverte : les mesures sont considerees periemes. */
    public void recordStale(UUID parcelId, Instant at) {
        merge(parcelId, state -> state.withSensorReading(at.minus(sensorTtl).minusMillis(1)));
    }

    public boolean isKnown(UUID parcelId) {
        return states.containsKey(parcelId);
    }

    /** Instantane de couverture, vide si la parcelle n'a jamais ete vue. */
    public Optional<CoverageSnapshot> snapshot(UUID parcelId, Instant now) {
        CoverageState state = states.get(parcelId);
        if (state == null) {
            return Optional.empty();
        }
        return Optional.of(snapshot(parcelId, state, now));
    }

    public Map<UUID, CoverageSnapshot> snapshots(Instant now) {
        Map<UUID, CoverageSnapshot> result = new ConcurrentHashMap<>();
        states.forEach((parcelId, state) -> result.put(parcelId, snapshot(parcelId, state, now)));
        return Map.copyOf(result);
    }

    private CoverageSnapshot snapshot(UUID parcelId, CoverageState state, Instant now) {
        boolean sensorFresh = isFresh(state.lastSensorReadingAt(), now, sensorTtl);
        boolean weatherFresh = isFresh(state.lastWeatherAt(), now, weatherTtl);
        boolean degraded = !sensorFresh || !weatherFresh;
        return new CoverageSnapshot(parcelId, sensorFresh, weatherFresh, degraded, reason(sensorFresh, weatherFresh));
    }

    private static boolean isFresh(Instant at, Instant now, Duration ttl) {
        return at != null && !at.isBefore(now.minus(ttl));
    }

    private static String reason(boolean sensorFresh, boolean weatherFresh) {
        if (!sensorFresh && !weatherFresh) {
            return "Aucune donnee recente : capteurs et meteo perimes";
        }
        if (!sensorFresh) {
            return "Mesures de capteurs perimees";
        }
        if (!weatherFresh) {
            return "Donnees meteo perimees";
        }
        return null;
    }

    private void merge(UUID parcelId, UnaryOperator<CoverageState> update) {
        states.merge(parcelId, update.apply(CoverageState.UNKNOWN), (current, ignored) -> update.apply(current));
    }
}
