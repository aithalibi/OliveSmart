package ma.olivesmart.irrigation.application;

import java.util.List;

import ma.olivesmart.common.domain.irrigation.IrrigationConstants;
import ma.olivesmart.irrigation.application.predictor.MlPredictor;
import ma.olivesmart.irrigation.application.predictor.Predictor;
import ma.olivesmart.irrigation.domain.DoseComputation;
import ma.olivesmart.irrigation.domain.ParcelSignals;
import ma.olivesmart.irrigation.infrastructure.ml.MlPrediction;

import org.springframework.stereotype.Component;

/**
 * Assemblage de la dose finale a partir de la sortie du predicteur.
 *
 * <p>Repartition des responsabilites :</p>
 * <ul>
 *   <li>les <strong>garde-fous metier</strong> (plafond de debit, pluie prevue,
 *       quota, dose negligeable) vivent une seule fois, dans le worker Python ;</li>
 *   <li>le service Java conserve uniquement un <strong>plafonnement de
 *       securite</strong> {@code 9 mm x horizon} et, pour les replis FAO-56,
 *       l'application locale des regles.</li>
 * </ul>
 *
 * <p>Cette classe est sans etat et sans acces externe, donc testable de facon
 * deterministe.</p>
 */
@Component
public class DoseCalculator {

    /** Demi-largeur relative de l'intervalle de confiance pour les replis locaux. */
    private static final double INTERVAL_HALF_WIDTH_RATIO = 0.25;

    /** Majoration de l'incertitude imposee lorsque les donnees sont degradees. */
    private static final double DEGRADED_INTERVAL_MULTIPLIER = 2.0;

    /**
     * Calcule la dose finale pour une parcelle.
     *
     * @param signals   signaux d'entree deja rassembles
     * @param predictor modele retenu
     * @return dose finale, intervalle et drapeaux
     */
    public DoseComputation compute(ParcelSignals signals, Predictor predictor) {
        int horizon = signals.horizonDays();
        double raw = predictor.predictNetDoseMm(signals);

        if (!Double.isFinite(raw)) {
            return new DoseComputation(0.0, 0.0, 0.0, 0.0, List.of());
        }

        MlPrediction prediction = predictor instanceof MlPredictor ml
                ? ml.lastPrediction().orElse(null)
                : null;

        if (prediction != null) {
            return fromMl(prediction, horizon);
        }
        return fromFallback(raw, signals, horizon);
    }

    /** Le worker a deja applique les regles : on ne garde que le plafond de securite. */
    private static DoseComputation fromMl(MlPrediction prediction, int horizon) {
        double ceiling = IrrigationConstants.MAX_MM_PER_DAY * horizon;
        double dose = Math.max(0.0, Math.min(prediction.doseMm(), ceiling));

        MlPrediction.Uncertainty uncertainty = prediction.uncertainty();
        double low = uncertainty == null ? 0.0 : Math.max(0.0, uncertainty.lowMm());
        double high = uncertainty == null ? dose : Math.min(ceiling, uncertainty.highMm());

        // La dose sure de securite majore la borne haute quand elle existe.
        double safety = uncertainty == null ? 0.0 : uncertainty.safetyDoseMm();
        if (safety > 0) {
            high = Math.min(ceiling, Math.max(high, safety));
        }
        return new DoseComputation(round1(prediction.rawModelDoseMm()), dose, low, high,
                prediction.ruleFlags());
    }

    /** Repli FAO-56 local : les regles doivent alors etre appliquees ici. */
    private static DoseComputation fromFallback(double raw, ParcelSignals signals, int horizon) {
        var ctx = new ma.olivesmart.common.domain.irrigation.BusinessContext(
                IrrigationConstants.MAX_MM_PER_DAY,
                signals.rainSumMm(),
                IrrigationConstants.RAIN_SKIP_MM,
                signals.waterQuotaM3Ha(),
                IrrigationConstants.MIN_DOSE_MM);

        var outcome = ma.olivesmart.common.domain.irrigation.DoseGuardRails.apply(raw, horizon, ctx);
        double dose = outcome.doseMm();

        double halfWidth = dose * INTERVAL_HALF_WIDTH_RATIO
                * (signals.isDegraded() ? DEGRADED_INTERVAL_MULTIPLIER : 1.0);
        double low = Math.max(
                ma.olivesmart.common.domain.irrigation.DoseGuardRails.clipToHorizon(
                        dose - halfWidth, horizon), 0.0);
        double high = ma.olivesmart.common.domain.irrigation.DoseGuardRails.clipToHorizon(
                dose + halfWidth, horizon);

        List<String> flags = outcome.flags().stream()
                .map(ma.olivesmart.common.domain.irrigation.DoseRuleFlag::name)
                .toList();
        return new DoseComputation(round1(raw), dose, low, high, flags);
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}