package ma.olivesmart.analytics.domain;

import java.util.List;

/**
 * Indicateurs de qualite calcules sur une fenetre glissante.
 *
 * @param rmseMm          erreur quadratique moyenne (mm)
 * @param maeMm           erreur absolue moyenne (mm)
 * @param biasMm          biais moyen signe (mm)
 * @param coveragePct     part des observations couvertes par l'intervalle (%)
 * @param meanWidthMm     largeur moyenne de l'intervalle (mm)
 * @param sampleSize      nombre d'observations retenues
 */
public record IndicateurQualite(
        double rmseMm,
        double maeMm,
        double biasMm,
        double coveragePct,
        double meanWidthMm,
        int sampleSize) {

    /**
     * Calcule les indicateurs d'un echantillon de paires.
     *
     * @param observations observations de la fenetre
     * @return indicateurs, tous nuls si l'echantillon est vide
     */
    public static IndicateurQualite of(List<PaireObservation> observations) {
        if (observations == null || observations.isEmpty()) {
            return new IndicateurQualite(0.0, 0.0, 0.0, 0.0, 0.0, 0);
        }
        double sumSquared = 0.0;
        double sumAbsolute = 0.0;
        double sumError = 0.0;
        double sumWidth = 0.0;
        int covered = 0;
        for (PaireObservation o : observations) {
            double error = o.errorMm();
            sumSquared += error * error;
            sumAbsolute += Math.abs(error);
            sumError += error;
            sumWidth += o.intervalWidthMm();
            if (o.covered()) {
                covered++;
            }
        }
        int n = observations.size();
        return new IndicateurQualite(
                round2(Math.sqrt(sumSquared / n)),
                round2(sumAbsolute / n),
                round2(sumError / n),
                round2(covered * 100.0 / n),
                round2(sumWidth / n),
                n);
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
