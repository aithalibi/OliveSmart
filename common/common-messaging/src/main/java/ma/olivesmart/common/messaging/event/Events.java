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

    // --- catalogue cible (diagrammes sprint 2) -----------------------------

    /** Parcelle creee, modifiee, archivee ou profil agronomique mis a jour. */
    public record FarmParcelChanged(UUID parcelId, UUID farmId, String changeType,
                                    Double latitude, Double longitude, Integer altitudeM,
                                    Double tawMm, Double kc) {
    }

    /** Recommandation calculee, quel que soit son statut de sortie. */
    public record IrrigationRecommendationGenerated(UUID parcelId, UUID recommendationId,
                                                    String status, double doseMm, String modelCode,
                                                    String modelVersion, String computationMode) {
    }

    /** Decision de l'agronome sur une recommandation en attente. */
    public record IrrigationRecommendationDecided(UUID parcelId, UUID recommendationId,
                                                  UUID agronomistId, String decision,
                                                  Double validatedDoseMm, String comment) {
    }

    /** Irrigation reellement appliquee par l'exploitant. */
    public record IrrigationApplied(UUID parcelId, UUID recommendationId, Instant startedAt,
                                    int durationMin, double flowM3h, double volumeM3, double mmEquivalent) {
    }

    /** Qualite du modele degradee sur la fenetre glissante. */
    public record QualityDegraded(UUID parcelId, String modelCode, String modelVersion,
                                  String metric, double value, double threshold, int sampleSize) {
    }

    /** Recalibration demandee au service de prediction. */
    public record RecalibrationRequested(String modelCode, String modelVersion, String reason,
                                         int windowDays) {
    }

    /** Recommandation prete a etre validee par un agronome. */
    public record RecommendationAwaitingValidation(UUID parcelId, UUID recommendationId,
                                                   UUID agronomistId, double doseMm) {
    }

    /** Sonde sans mesure recente : recommandation bloquee. */
    public record ProbeStale(UUID parcelId, UUID sensorId, long ageDays) {
    }
}
