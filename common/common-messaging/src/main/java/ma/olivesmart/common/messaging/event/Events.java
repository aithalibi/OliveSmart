package ma.olivesmart.common.messaging.event;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Charges utiles des 18 evenements du cahier des charges (T2.13).
 *
 * <p>Chaque enregistrement est immuable : les consommateurs ne peuvent pas
 * alterer l'historique qu'ils recoivent.</p>
 */
public final class Events {

    private Events() {
    }

    // --- E1-E3 : parcelle -------------------------------------------------

    public record ParcelCreated(UUID parcelId, UUID ownerId, String name, double areaHa) {
    }

    public record ParcelUpdated(UUID parcelId, String name, double areaHa) {
    }

    public record ParcelArchived(UUID parcelId, String reason) {
    }

    // --- E4-E5 : meteo ----------------------------------------------------

    public record Et0Computed(UUID parcelId, LocalDate day, double et0Mm, double kc, double etcMm) {
    }

    public record WeatherFetchFailed(String source, LocalDate day, String reason) {
    }

    // --- E6 : previsions --------------------------------------------------

    public record ForecastUpdated(UUID parcelId, LocalDate from, LocalDate to,
                                  double rainSumMm, double et0SumMm, String modelVersion) {
    }

    // --- E7-E9 : capteurs -------------------------------------------------

    public record SensorReadingIngested(UUID parcelId, UUID sensorId, Instant measuredAt, double humidityPct) {
    }

    public record SensorStale(UUID parcelId, UUID sensorId, long ageHours) {
    }

    public record SensorRegistered(UUID parcelId, UUID sensorId, String serial, String type) {
    }

    // --- E10-E12 : recommandation ----------------------------------------

    public record RecommendationIssued(UUID parcelId, UUID recommendationId, int horizonDays,
                                       double doseMm, String modelCode, String modelVersion,
                                       String reliability) {
    }

    public record RecommendationOverridden(UUID parcelId, UUID recommendationId,
                                           double plannedDoseMm, double appliedDoseMm, UUID actorId) {
    }

    public record DoseCapped(UUID parcelId, UUID recommendationId, double rawDoseMm,
                             double cappedDoseMm, List<String> flags) {
    }

    // --- E13-E14 : alertes -----------------------------------------------

    public record AlertRaised(UUID parcelId, UUID alertId, String severity, String code, String message) {
    }

    public record AlertAcknowledged(UUID parcelId, UUID alertId, UUID actorId, Instant acknowledgedAt) {
    }

    // --- E15-E17 : modele -------------------------------------------------

    public record ModelDriftDetected(String modelCode, String modelVersion, double metric, double threshold) {
    }

    public record CoverageDegraded(UUID parcelId, int sensorsOnline, int sensorsExpected) {
    }

    public record ModelVersionPromoted(String modelCode, String fromVersion, String toVersion, String approvedBy) {
    }

    // --- E18 : comptes ----------------------------------------------------

    public record UserRegistered(UUID userId, String email, List<String> roles) {
    }
}
