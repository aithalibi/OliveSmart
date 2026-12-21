package ma.olivesmart.analytics.domain;

/**
 * Paire (dose observee, dose predite) sur une irrigation terminee.
 *
 * @param parcelId        parcelle concernee
 * @param observedMm      dose effectivement appliquee (mm)
 * @param predictedMm     dose predite par le modele (mm)
 * @param intervalLowMm   borne basse de l'intervalle de prevision
 * @param intervalHighMm  borne haute de l'intervalle de prevision
 * @param day             jour de l'observation
 */
public record PaireObservation(
        java.util.UUID parcelId,
        double observedMm,
        double predictedMm,
        double intervalLowMm,
        double intervalHighMm,
        java.time.LocalDate day) {

    /** Erreur signee observee - predite (mm). */
    public double errorMm() {
        return observedMm - predictedMm;
    }

    /** Vrai si l'observation est couverte par l'intervalle de prevision. */
    public boolean covered() {
        return observedMm >= intervalLowMm && observedMm <= intervalHighMm;
    }

    /** Largeur de l'intervalle de prevision associe (mm). */
    public double intervalWidthMm() {
        return Math.max(0.0, intervalHighMm - intervalLowMm);
    }
}
