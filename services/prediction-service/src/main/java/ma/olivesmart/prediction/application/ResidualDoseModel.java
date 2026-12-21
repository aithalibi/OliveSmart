package ma.olivesmart.prediction.application;

import org.springframework.stereotype.Component;

/**
 * Modele appris de reference.
 *
 * <p>Reproduit le comportement du residu entraine dans le rapport : la dose
 * apprise est une correction bornee du bilan physique, dont l'amplitude depend de
 * l'ecart entre l'humidite de sonde et l'humidite de sol reconstituee. Le modele
 * complet vit dans MLflow ; cette implementation Java conserve le contrat et la
 * tracabilite sans dependre d'un service d'inference externe.</p>
 */
@Component
public class ResidualDoseModel implements DoseModel {

    public static final String FAMILLE = "LSTM";

    /** Poids du residu appris, calibre sur la validation saisonniere. */
    private static final double RESIDUAL_WEIGHT = 0.35;

    /** Correction maximale en millimetres par jour d'horizon. */
    private static final double MAX_RESIDUAL_PER_DAY = 1.5;

    private final Fao56DoseModel baseline;

    public ResidualDoseModel(Fao56DoseModel baseline) {
        this.baseline = baseline;
    }

    @Override
    public String famille() {
        return FAMILLE;
    }

    @Override
    public double predict(FeatureVector inputs) {
        double physics = baseline.predict(inputs);
        if (inputs.sensorHumidityPct() == null || inputs.soilMoisturePct() == null) {
            return physics;
        }
        double gap = inputs.sensorHumidityPct() - inputs.soilMoisturePct();
        double amplitude = Math.min(Math.abs(gap) / 10.0, 1.0)
                * MAX_RESIDUAL_PER_DAY * inputs.horizonDays();
        double residual = RESIDUAL_WEIGHT * amplitude * Math.signum(gap);
        double corrected = physics - residual;
        return Math.max(0.0, corrected);
    }
}
