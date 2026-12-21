package ma.olivesmart.prediction.api;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import ma.olivesmart.prediction.domain.CalibrationConforme;
import ma.olivesmart.prediction.domain.Modele;
import ma.olivesmart.prediction.domain.Prediction;
import ma.olivesmart.prediction.domain.StatutVersion;
import ma.olivesmart.prediction.domain.VersionModele;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Contrats REST du service de prediction. */
public final class PredictionDtos {

    private PredictionDtos() {
    }

    /**
     * Demande de prediction.
     *
     * @param parcelId          parcelle ciblee
     * @param horizonDays       3, 7 ou 14 ; 7 par defaut
     * @param et0SumMm          ET0 cumulee prevue (mm)
     * @param etcSumMm          ETc cumulee prevue (mm)
     * @param rainMm            pluie prevue cumulee (mm)
     * @param sensorHumidityPct humidite moyenne des sondes (%), facultative
     * @param probeAgeDays      age du dernier releve, facultatif
     * @param soilMoisturePct   humidite du sol reconstituee (%), facultative
     * @param tawMm             reserve utile (mm)
     * @param rawRatio          fraction facilement utilisable
     * @param kc                coefficient cultural
     * @param modelCode         modele impose, facultatif
     * @param weather           meteo de la fenetre, facultative (repli synthetique)
     */
    public record PredictionRequest(
            @NotNull(message = "parcelId obligatoire") UUID parcelId,
            Integer horizonDays,
            @DecimalMin("0.0") double et0SumMm,
            @DecimalMin("0.0") double etcSumMm,
            @DecimalMin("0.0") double rainMm,
            Double sensorHumidityPct,
            Long probeAgeDays,
            Double soilMoisturePct,
            @Positive double tawMm,
            @DecimalMin("0.0") double rawRatio,
            @DecimalMin("0.0") double kc,
            String modelCode,
            WeatherRequest weather) {
    }

    /**
     * Meteo observee ou prevue sur la fenetre d'irrigation.
     *
     * @param tmeanC   temperature moyenne (C)
     * @param tmaxC    temperature maximale (C)
     * @param tminC    temperature minimale (C)
     * @param rhPct    humidite relative moyenne (%)
     * @param u2Ms     vent a 2 m (m/s)
     * @param rsMjM2   rayonnement solaire (MJ/m2/j)
     * @param rain7Mm  pluie cumulee 7 j
     * @param rain14Mm pluie cumulee 14 j
     * @param rain30Mm pluie cumulee 30 j
     * @param dryDays  jours secs consecutifs
     */
    public record WeatherRequest(
            double tmeanC,
            double tmaxC,
            double tminC,
            double rhPct,
            double u2Ms,
            double rsMjM2,
            double rain7Mm,
            double rain14Mm,
            double rain30Mm,
            double dryDays) {
    }

    public record PredictionView(
            UUID id,
            UUID parcelId,
            String modelCode,
            String modelVersion,
            int horizonDays,
            double doseMm,
            double lowMm,
            double highMm,
            double intervalWidthMm,
            String strategy,
            boolean lowerBound,
            boolean degraded,
            String inputFingerprint,
            Instant producedAt) {

        public static PredictionView of(Prediction p, int horizonDays, boolean degraded) {
            return new PredictionView(p.getId(), p.getParcelId(), p.getModeleCode(), p.getVersion(),
                    horizonDays, p.getDoseMm(), p.getBasMm(), p.getHautMm(), p.largeurMm(),
                    p.getStrategie(), p.isBorneInferieure(), degraded, p.getEmpreinteEntree(),
                    p.getProduiteLe());
        }
    }

    public record ModelView(
            UUID id,
            String code,
            String label,
            int horizonDays,
            String family,
            String description) {

        public static ModelView of(Modele m) {
            return new ModelView(m.getId(), m.getCode(), m.getLibelle(), m.getHorizonJours(),
                    m.getFamille(), m.getDescription());
        }
    }

    public record ModelVersionView(
            UUID id,
            String version,
            String mlflowRunId,
            Integer simulationSeed,
            Integer trainingSeed,
            Double seasonalRmseMm,
            Double seasonalCoveragePct,
            StatutVersion status,
            Instant createdAt,
            Instant promotedAt,
            Instant archivedAt) {

        public static ModelVersionView of(VersionModele v) {
            return new ModelVersionView(v.getId(), v.getVersion(), v.getMlflowRunId(),
                    v.getGraineSimulation(), v.getGraineEntrainement(), v.getRmseSaisonniereMm(),
                    v.getCouvertureSaisonPct(), v.getStatut(), v.getCreeLe(), v.getPublieLe(),
                    v.getRetireLe());
        }
    }

    /** Etat du worker d'inference Python (artefacts OLV-3). */
    public record InferenceStatusView(
            boolean enabled,
            boolean reachable,
            String modelVersion,
            String modelName,
            int featureCount,
            String weatherSource,
            String trainedOn,
            Double rmseSeasonalMm,
            String detail) {
    }

    /** Enregistrement d'une nouvelle version entrainee. */
    public record VersionRequest(
            @NotBlank(message = "version obligatoire") String version,
            String mlflowRunId,
            Integer simulationSeed,
            Integer trainingSeed,
            Double seasonalRmseMm,
            Double seasonalCoveragePct) {
    }

    public record CalibrationView(
            UUID id,
            String modelCode,
            String version,
            String strategy,
            double level,
            double quantileMm,
            LocalDate windowStart,
            LocalDate windowEnd,
            int residualCount,
            Double observedCoveragePct) {

        public static CalibrationView of(CalibrationConforme c) {
            return new CalibrationView(c.getId(), c.getModeleCode(), c.getVersion(),
                    c.getStrategie(), c.getNiveau(), c.getQuantileMm(), c.getFenetreDebut(),
                    c.getFenetreFin(), c.getNbResidus(), c.getCouvertureObserveePct());
        }
    }

    /**
     * Recalibration conforme sur residus observes.
     *
     * @param modelCode      modele a recalibrer
     * @param version        version concernee
     * @param residualsMm    residus absolus observes (|observe - predit|)
     * @param windowStart    debut de la fenetre
     * @param windowEnd      fin de la fenetre
     * @param level          niveau de couverture vise, 0.90 par defaut
     */
    public record CalibrationRequest(
            @NotBlank(message = "modelCode obligatoire") String modelCode,
            @NotBlank(message = "version obligatoire") String version,
            @NotNull(message = "residus obligatoires") List<@DecimalMin("0.0") Double> residualsMm,
            LocalDate windowStart,
            LocalDate windowEnd,
            Double level) {
    }
}
