package ma.olivesmart.irrigation.infrastructure.ml;

import java.util.List;

/**
 * Reponse du worker Python {@code ml-inference-service} pour un horizon donne.
 *
 * <p>Les garde-fous metier (plafond de debit, pluie prevue, quota, dose
 * negligeable) sont appliques cote Python : {@code doseMm} est deja la dose
 * finale. {@code rawModelDoseMm} est la sortie brute du modele, conservee pour
 * la tracabilite et le plafonnement Java de securite.</p>
 */
public record MlPrediction(
        double doseMm,
        double doseM3PerHa,
        double rawModelDoseMm,
        String status,
        List<String> ruleFlags,
        Uncertainty uncertainty,
        String modelName,
        String modelVersion,
        long probeAgeDays,
        int horizonDays,
        long latencyMs) {

    public MlPrediction {
        ruleFlags = ruleFlags == null ? List.of() : List.copyOf(ruleFlags);
    }

    /** Vrai si le worker a pu s'appuyer sur une sonde fraiche. */
    public boolean nominal() {
        return "OK".equalsIgnoreCase(status);
    }

    /** Intervalle conforme et dose de securite associes a la prediction. */
    public record Uncertainty(String level, String method, double lowMm, double highMm,
                              double safetyDoseMm) {
    }
}