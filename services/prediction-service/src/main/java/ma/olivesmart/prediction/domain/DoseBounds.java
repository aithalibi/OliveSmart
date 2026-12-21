package ma.olivesmart.prediction.domain;

import java.util.List;

/**
 * Garde-fous numeriques communs aux modeles de dose.
 *
 * <p>Le plafond suit le debit systeme : {@code 9 mm/j x horizon}, ce qui rend la
 * borne dependante de l'horizon retenu (rapport de recherche).</p>
 */
public final class DoseBounds {

    /** Debit systeme maximal (mm/jour). */
    public static final double MAX_MM_PER_DAY = 9.0;

    private DoseBounds() {
    }

    /**
     * Plafond agronomique pour un horizon donne.
     *
     * @param horizonDays horizon en jours (3, 7 ou 14)
     * @return dose maximale autorisee en millimetres
     */
    public static double capMm(int horizonDays) {
        return MAX_MM_PER_DAY * horizonDays;
    }

    /**
     * Borne une dose brute et son intervalle dans {@code [0 ; cap]}.
     *
     * @param doseMm dose predite
     * @param halfWidthMm demi-largeur de l'intervalle
     * @param horizonDays horizon retenu
     * @return triplet (dose, bas, haut) borne
     */
    public static Interval clamp(double doseMm, double halfWidthMm, int horizonDays) {
        double cap = capMm(horizonDays);
        double dose = clampValue(doseMm, cap);
        double bas = clampValue(dose - Math.abs(halfWidthMm), cap);
        double haut = clampValue(dose + Math.abs(halfWidthMm), cap);
        return new Interval(dose, Math.min(bas, dose), Math.max(haut, dose));
    }

    /**
     * Quantile empirique d'un echantillon de residus absolus.
     *
     * @param residuals residus absolus, non vides
     * @param level     niveau de couverture dans ]0;1[
     * @return quantile interpole lineairement (methode "nearest-rank etendue")
     */
    public static double quantile(List<Double> residuals, double level) {
        if (residuals == null || residuals.isEmpty()) {
            throw new IllegalArgumentException("Aucun residu disponible pour la calibration");
        }
        if (level <= 0 || level >= 1) {
            throw new IllegalArgumentException("Le niveau doit etre dans ]0;1[");
        }
        double[] sorted = residuals.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        double position = level * (sorted.length - 1);
        int lower = (int) Math.floor(position);
        int upper = (int) Math.ceil(position);
        if (lower == upper) {
            return sorted[lower];
        }
        double weight = position - lower;
        return sorted[lower] * (1 - weight) + sorted[upper] * weight;
    }

    private static double clampValue(double value, double cap) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        return Math.min(Math.max(value, 0.0), cap);
    }

    /** Intervalle de prevision borne. */
    public record Interval(double doseMm, double lowMm, double highMm) {
    }
}
