package ma.olivesmart.monitoring.application;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import ma.olivesmart.common.domain.exception.DomainException;
import ma.olivesmart.monitoring.domain.CoverageSnapshot;
import ma.olivesmart.monitoring.domain.CoverageTracker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Calcul de la couverture des donnees par parcelle.
 *
 * <p>Le service n'interroge aucune base tierce : la fraicheur provient uniquement
 * des evenements de capteurs et de meteo consommes par ce service.</p>
 */
@Service
public class CoverageService {

    private static final Logger log = LoggerFactory.getLogger(CoverageService.class);

    private final CoverageTracker tracker;

    public CoverageService(CoverageTracker tracker) {
        this.tracker = tracker;
    }

    public CoverageSnapshot snapshot(UUID parcelId, Instant now) {
        return tracker.snapshot(parcelId, now)
                .orElseThrow(() -> new DomainException("COVERAGE_UNKNOWN",
                        "Aucune donnee connue pour la parcelle " + parcelId));
    }

    public Map<UUID, CoverageSnapshot> snapshots(Instant now) {
        return tracker.snapshots(now);
    }

    /**
     * Enregistre une lecture de capteur et signale les parcelles qui basculent
     * a l'etat degrade, afin de publier l'evenement correspondant.
     */
    public Optional<CoverageSnapshot> recordSensorReading(UUID parcelId, Instant at, Instant now) {
        boolean wasDegraded = tracker.snapshot(parcelId, now).map(CoverageSnapshot::degraded).orElse(false);
        boolean wasKnown = tracker.isKnown(parcelId);
        tracker.recordSensorReading(parcelId, at);
        CoverageSnapshot current = tracker.snapshot(parcelId, now).orElseThrow();
        if (current.degraded() && (!wasKnown || !wasDegraded)) {
            log.warn("Couverture degradee pour la parcelle {} : {}", parcelId, current.reason());
            return Optional.of(current);
        }
        return Optional.empty();
    }

    public void recordWeather(UUID parcelId, Instant at) {
        tracker.recordWeather(parcelId, at);
    }

    /** Marque la parcelle comme non couverte par des mesures recentes. */
    public void recordStale(UUID parcelId, Instant at) {
        tracker.recordStale(parcelId, at);
    }

    public Optional<CoverageSnapshot> snapshotQuietly(UUID parcelId, Instant now) {
        return tracker.snapshot(parcelId, now);
    }
}
