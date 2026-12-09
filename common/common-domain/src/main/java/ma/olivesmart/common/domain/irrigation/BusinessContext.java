package ma.olivesmart.common.domain.irrigation;

/**
 * Contexte metier transmis au moteur de regles (quota, pluie prevue, debit systeme).
 * Tous les champs sont optionnels sauf lorsqu'ils sont explicitement requis par la regle.
 */
public record BusinessContext(
        double maxMmPerDay,
        double rainForecastMm,
        double rainSkipMm,
        Double waterQuotaM3Ha,
        double minDoseMm
) {

    public static BusinessContext defaults(double rainForecastMm) {
        return new BusinessContext(
                IrrigationConstants.MAX_MM_PER_DAY,
                rainForecastMm,
                IrrigationConstants.RAIN_SKIP_MM,
                null,
                IrrigationConstants.MIN_DOSE_MM);
    }

    public static BusinessContext defaults() {
        return defaults(0.0);
    }

    public BusinessContext {
        if (!Double.isFinite(maxMmPerDay) || maxMmPerDay <= 0) {
            throw new IllegalArgumentException("maxMmPerDay doit etre strictement positif");
        }
        if (!Double.isFinite(minDoseMm) || minDoseMm < 0) {
            throw new IllegalArgumentException("minDoseMm doit etre positif ou nul");
        }
    }
}
