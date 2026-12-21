package ma.olivesmart.analytics.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import ma.olivesmart.analytics.domain.AlerteQualite;
import ma.olivesmart.analytics.domain.IndicateurAgro;
import ma.olivesmart.analytics.domain.IndicateurQualite;
import ma.olivesmart.analytics.domain.MesureDerive;
import ma.olivesmart.analytics.domain.Observation;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Contrats REST du service analytics. */
public final class AnalyticsDtos {

    private AnalyticsDtos() {
    }

    /**
     * Enregistrement d'une observation.
     *
     * @param parcelId       parcelle concernee
     * @param day            jour de l'irrigation
     * @param observedMm     dose appliquee (mm)
     * @param predictedMm    dose predite (mm)
     * @param intervalLowMm  borne basse de l'intervalle
     * @param intervalHighMm borne haute de l'intervalle
     * @param modelCode      modele utilise
     * @param modelVersion   version utilisee
     */
    public record ObservationRequest(
            @NotNull(message = "parcelId obligatoire") UUID parcelId,
            @NotNull(message = "day obligatoire") LocalDate day,
            @PositiveOrZero double observedMm,
            @PositiveOrZero double predictedMm,
            @PositiveOrZero double intervalLowMm,
            @PositiveOrZero double intervalHighMm,
            @NotBlank(message = "modelCode obligatoire") String modelCode,
            @NotBlank(message = "modelVersion obligatoire") String modelVersion) {
    }

    public record ObservationView(
            UUID id,
            UUID parcelId,
            LocalDate day,
            double observedMm,
            double predictedMm,
            double residualMm,
            double intervalLowMm,
            double intervalHighMm,
            boolean covered,
            String modelCode,
            String modelVersion,
            Boolean reference,
            Instant recordedAt) {

        public static ObservationView of(Observation o) {
            return new ObservationView(o.getId(), o.getParcelId(), o.getDay(), o.getObservedMm(),
                    o.getPredictedMm(), round2(o.residualMm()), o.getIntervalLowMm(),
                    o.getIntervalHighMm(), o.toPaire().covered(), o.getModeleCode(),
                    o.getModeleVersion(), o.isReference(), o.getEnregistreeLe());
        }
    }

    public record QualityView(
            String modelCode,
            LocalDate from,
            LocalDate to,
            IndicateurQualite metrics,
            boolean withinThresholds,
            List<String> breaches) {

        public static QualityView of(String modelCode, LocalDate from, LocalDate to,
                                     IndicateurQualite metrics, List<String> breaches) {
            return new QualityView(modelCode, from, to, metrics, breaches.isEmpty(), breaches);
        }
    }

    /**
     * Point de la courbe de couverture.
     *
     * @param day         jour du point
     * @param coveragePct couverture cumulee a cette date (%)
     * @param widthMm     largeur moyenne de l'intervalle (mm)
     * @param sampleSize  effectif cumule
     */
    public record CoveragePoint(LocalDate day, double coveragePct, double widthMm, int sampleSize) {
    }

    public record DriftView(
            String modelCode,
            LocalDate from,
            LocalDate to,
            MesureDerive measure,
            boolean degraded) {
    }

    public record AlertView(
            UUID id,
            String modelCode,
            String modelVersion,
            String metric,
            double value,
            double threshold,
            String message,
            Instant raisedAt,
            Instant resolvedAt,
            boolean open) {

        public static AlertView of(AlerteQualite a) {
            return new AlertView(a.getId(), a.getModeleCode(), a.getModeleVersion(), a.getMetrique(),
                    a.getValeur(), a.getSeuil(), a.getMessage(), a.getLeveeLe(), a.getResolueLe(),
                    a.isOuverte());
        }
    }

    /**
     * Demande de recalibration adressee au service de prediction.
     *
     * @param modelCode  modele a recalibrer
     * @param reason     motif (derive, biais, couverture)
     * @param windowDays fenetre glissante en jours
     */
    public record RecalibrationView(String modelCode, String modelVersion, String reason,
                                    int windowDays, Instant requestedAt) {
    }

    public record AgroIndicatorView(
            int campaignYear,
            double originalVolumeM3,
            double appliedVolumeM3,
            double savedVolumeM3,
            long irrigationsCount,
            double avgDoseMm,
            double coveragePct) {

        public static AgroIndicatorView of(IndicateurAgro i) {
            return new AgroIndicatorView(i.campaignYear(), i.originalVolumeM3(),
                    i.appliedVolumeM3(), i.savedVolumeM3(), i.irrigationsCount(), i.avgDoseMm(),
                    i.coveragePct());
        }
    }

    public record CampaignReportView(
            int campaignYear,
            IndicateurQualite quality,
            AlertView worstAlert,
            AgroIndicatorView agro) {
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
