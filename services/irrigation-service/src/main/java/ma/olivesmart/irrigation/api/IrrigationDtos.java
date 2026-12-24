package ma.olivesmart.irrigation.api;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import ma.olivesmart.common.domain.irrigation.DecisionHumaine;
import ma.olivesmart.common.domain.irrigation.ModeCalcul;
import ma.olivesmart.common.domain.irrigation.ResultatRegle;
import ma.olivesmart.common.domain.irrigation.StatutRecommandation;
import ma.olivesmart.irrigation.domain.BilanHydrique;
import ma.olivesmart.irrigation.domain.DecisionSecurite;
import ma.olivesmart.irrigation.domain.IrrigationAppliqueeEntity;
import ma.olivesmart.irrigation.domain.ParametreSecurite;
import ma.olivesmart.irrigation.domain.Recommandation;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Contrats REST du service irrigation. */
public final class IrrigationDtos {

    private IrrigationDtos() {
    }

    // --- recommandation ---------------------------------------------------

    /**
     * Etat du worker d'inference ML.
     *
     * @param workerReachable vrai si {@code /health} repond
     * @param modelVersion    version du modele servi, null si injoignable
     * @param featureCount    nombre de variables attendues par le modele
     * @param activeSource    source utilisee pour la prochaine recommandation
     * @param detail          message lisible pour l'operateur
     */
    public record ModelStatusView(
            boolean workerReachable,
            String modelVersion,
            int featureCount,
            String activeSource,
            String detail) {
    }

    /**
     * Demande de recommandation.
     *
     * @param parcelId    parcelle ciblee, obligatoire
     * @param horizonDays horizon en jours : 3, 7 ou 14 ; 7 par defaut
     */
    public record RecommendationRequest(
            @NotNull(message = "parcelId obligatoire") UUID parcelId,
            Integer horizonDays) {
    }

    /**
     * Decision d'un agronome sur une recommandation en attente.
     *
     * @param decision      VALIDEE, MODIFIEE ou REJETEE
     * @param doseMm        dose retenue lorsque la decision est MODIFIEE
     * @param commentaire   justification libre
     */
    public record DecisionRequest(
            @NotNull(message = "decision obligatoire") DecisionHumaine decision,
            @DecimalMin(value = "0.0", message = "la dose doit etre positive ou nulle") Double doseMm,
            String commentaire) {
    }

    /** Vue synthetique d'une recommandation. */
    public record RecommendationView(
            UUID id,
            UUID parcelId,
            int horizonDays,
            String status,
            double doseMm,
            Double validatedDoseMm,
            double doseM3Ha,
            double intervalLowMm,
            double intervalHighMm,
            String modelCode,
            String modelVersion,
            ModeCalcul computationMode,
            boolean nominalLevel,
            String blockReason,
            UUID agronomistId,
            String decisionComment,
            Instant decidedAt,
            Instant generatedAt,
            Instant updatedAt,
            String predictionSource,
            String fallbackReason,
            Instant inputMeasuredAt) {

        public static RecommendationView of(Recommandation r) {
            return new RecommendationView(r.getId(), r.getParcelId(), r.getHorizonJours(),
                    r.getStatut().name(), r.getDoseMm(), r.getDoseValideeMm(), r.getVolumeM3Ha(),
                    r.getIntervalleBasMm(), r.getIntervalleHautMm(), r.getModeleCode(),
                    r.getVersionModele(), r.getModeCalcul(), r.isNiveauNominal(), r.getMotifBlocage(),
                    r.getAgronomeId(), r.getCommentaireDecision(), r.getDecideLe(), r.getGenereeLe(),
                   r.getMiseAJourLe(), r.getPredictionSource(), r.getFallbackReason(),
                   r.getInputMeasuredAt());
        }
    }

    /** Decision de securite tracee. */
    public record DecisionSecuriteView(String rule, ResultatRegle outcome, String detail) {

        public static DecisionSecuriteView of(DecisionSecurite d) {
            return new DecisionSecuriteView(d.getRegle(), ResultatRegle.valueOf(d.getResultat()),
                    d.getDetail());
        }
    }

    /**
     * Trace complete d'une recommandation : entrees, regles evaluees et
     * decisions successives.
     */
    public record RecommendationTraceView(
            RecommendationView recommendation,
            List<String> inputs,
            List<String> appliedRules,
            List<DecisionSecuriteView> securityDecisions) {

        public static RecommendationTraceView of(Recommandation r) {
            return new RecommendationTraceView(RecommendationView.of(r), r.getVecteurJson(),
                    r.getRegles(),
                    r.getDecisions().stream().map(DecisionSecuriteView::of).toList());
        }
    }

    // --- application ------------------------------------------------------

    /**
     * Declaration d'une irrigation appliquee.
     *
     * @param parcelId          parcelle irriguee
     * @param recommendationId  recommandation suivie, facultative
     * @param startedAt         debut de l'application
     * @param durationMin       duree en minutes
     * @param flowM3h           debit en m3/h
     */
    public record ApplicationRequest(
            @NotNull(message = "parcelId obligatoire") UUID parcelId,
            UUID recommendationId,
            Instant startedAt,
            @Positive(message = "la duree doit etre strictement positive") int durationMin,
            @Positive(message = "le debit doit etre strictement positif") double flowM3h) {
    }

    public record ApplicationView(
            UUID id,
            UUID parcelId,
            UUID recommendationId,
            Instant startedAt,
            int durationMin,
            double flowM3h,
            double volumeM3,
            double mmEquivalent,
            Instant declaredAt) {

        public static ApplicationView of(IrrigationAppliqueeEntity a) {
            return new ApplicationView(a.getId(), a.getParcelId(), a.getRecommandationId(),
                    a.getDebut(), a.getDureeMin(), a.getDebitM3h(), a.getVolumeM3(),
                    a.getMmEquivalent(), a.getDeclareeLe());
        }
    }

    // --- parametres de securite ------------------------------------------

    public record SafetyParameterView(UUID id, String code, int horizonDays, double value) {

        public static SafetyParameterView of(ParametreSecurite p) {
            return new SafetyParameterView(p.getId(), p.getCode(), p.getHorizonJours(), p.getValeur());
        }
    }

    public record SafetyParameterUpdate(
            @NotBlank(message = "code obligatoire") String code,
            @Positive(message = "horizon obligatoire") int horizonDays,
            @DecimalMin(value = "0.0", message = "la valeur doit etre positive ou nulle") double value) {
    }

    // --- bilan hydrique ---------------------------------------------------

    public record WaterBalanceView(
            UUID parcelId,
            LocalDate from,
            LocalDate to,
            double deficitDrMm,
            double rainPeMm,
            double etcSumMm,
            double dStarMm,
            double eta,
            double targetMm,
            List<Double> dailyDeficitMm) {

        public static WaterBalanceView of(BilanHydrique b) {
            return new WaterBalanceView(b.parcelId(), b.from(), b.to(), b.deficitDrMm(),
                    b.pluiePeMm(), b.etcSumMm(), b.dEtoileMm(), b.eta(), b.cibleMm(),
                    b.dailyDrMm());
        }
    }

    /** Filtre d'historique : parcelle et/ou statut. */
    public record RecommendationFilter(UUID parcelId, StatutRecommandation status) {
    }

    /**
     * Vue consolidée multi-parcelles pour le tableau de bord agronome : dernière
     * recommandation, dernier bilan hydrique et santé de la sonde par parcelle.
     */
    public record ParcelScheduleView(
            UUID parcelId,
            String parcelName,
            Integer horizonDays,
            String status,
            double doseMm,
            double intervalLowMm,
            double intervalHighMm,
            Double deficitDrMm,
            Double dStarMm,
            Double targetMm,
            Double stressRatio,
            boolean sensorStale,
            String modelCode) {
    }
}
