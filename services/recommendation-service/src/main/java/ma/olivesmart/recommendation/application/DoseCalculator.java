package ma.olivesmart.recommendation.application;

import java.util.List;

import ma.olivesmart.common.domain.irrigation.BusinessContext;
import ma.olivesmart.common.domain.irrigation.DoseGuardRails;
import ma.olivesmart.common.domain.irrigation.DoseOutcome;
import ma.olivesmart.common.domain.irrigation.DoseRuleFlag;
import ma.olivesmart.common.domain.irrigation.IrrigationConstants;
import ma.olivesmart.recommendation.application.predictor.Predictor;
import ma.olivesmart.recommendation.domain.DoseComputation;
import ma.olivesmart.recommendation.domain.ParcelSignals;

import org.springframework.stereotype.Component;

/**
 * Orchestration du calcul de dose : predicteur puis garde-fous.
 *
 * <p>Cette classe est volontairement sans etat et sans acces externe, ce qui la
 * rend testable de facon deterministe et reutilisable par tout predicteur.</p>
 */
@Component
public class DoseCalculator {

    /**
     * Demi-largeur relative de l'intervalle de confiance. Une incertitude de 25 %
     * encadre la variabilite observee dans le notebook sur les horizons courts.
     */
    private static final double INTERVAL_HALF_WIDTH_RATIO = 0.25;

    /** Majoration de l'incertitude imposee lorsque les donnees sont degradees. */
    private static final double DEGRADED_INTERVAL_MULTIPLIER = 2.0;

    /**
     * Calcule la dose finale pour une parcelle.
     *
     * @param signals signaux d'entree deja rassembles
     * @param predictor modele retenu
     * @return dose finale, intervalle et drapeaux
     */
    public DoseComputation compute(ParcelSignals signals, Predictor predictor) {
        int horizon = signals.horizonDays();
        double raw = predictor.predictNetDoseMm(signals);

        BusinessContext ctx = new BusinessContext(
                IrrigationConstants.MAX_MM_PER_DAY,
                signals.rainSumMm(),
                IrrigationConstants.RAIN_SKIP_MM,
                signals.waterQuotaM3Ha(),
                IrrigationConstants.MIN_DOSE_MM);

        DoseOutcome outcome = DoseGuardRails.apply(raw, horizon, ctx);
        double dose = outcome.doseMm();

        double halfWidth = dose * INTERVAL_HALF_WIDTH_RATIO
                * (signals.isDegraded() ? DEGRADED_INTERVAL_MULTIPLIER : 1.0);
        double low = Math.max(DoseGuardRails.clipToHorizon(dose - halfWidth, horizon), 0.0);
        double high = DoseGuardRails.clipToHorizon(dose + halfWidth, horizon);

        return new DoseComputation(round1(raw), dose, low, high, flagNames(outcome.flags()));
    }

    private static List<String> flagNames(List<DoseRuleFlag> flags) {
        return flags.stream().map(Enum::name).toList();
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
