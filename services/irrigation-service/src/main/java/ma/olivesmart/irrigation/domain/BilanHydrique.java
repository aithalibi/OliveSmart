package ma.olivesmart.irrigation.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Bilan hydrique FAO-56 reconstitue sur une fenetre glissante.
 *
 * <p>{@code deficitDrMm} est le stock initial ; la cible suit
 * {@code y = (1/eta) * max(0, Dr + sum(ETc - Pe) - D*)}.</p>
 *
 * @param parcelId      parcelle concernee
 * @param from          premier jour de la fenetre
 * @param to            dernier jour de la fenetre (inclus)
 * @param deficitDrMm   deficit initial reconstitue
 * @param pluiePeMm     pluies efficaces cumulees
 * @param etcSumMm      evapotranspiration culture cumulee
 * @param dEtoileMm     seuil de declenchement applique
 * @param eta           efficience d'application appliquee
 * @param cibleMm       dose cible issue de la formule
 * @param dailyDrMm     deficit de fin de journee, un point par jour
 */
public record BilanHydrique(
        UUID parcelId,
        LocalDate from,
        LocalDate to,
        double deficitDrMm,
        double pluiePeMm,
        double etcSumMm,
        double dEtoileMm,
        double eta,
        double cibleMm,
        List<Double> dailyDrMm) {

    public BilanHydrique {
        dailyDrMm = List.copyOf(dailyDrMm);
    }

    /**
     * Applique la formule cible du rapport de recherche.
     *
     * @param drMm    deficit initial (mm)
     * @param etcMm   ETc cumulee (mm)
     * @param peMm    pluies efficaces cumulees (mm)
     * @param dStarMm seuil de declenchement (mm)
     * @param eta     efficience d'application
     * @return dose cible en millimetres
     */
    public static double cibleMm(double drMm, double etcMm, double peMm, double dStarMm, double eta) {
        if (!Double.isFinite(eta) || eta <= 0) {
            throw new IllegalArgumentException("eta doit etre strictement positif");
        }
        return Math.max(0.0, drMm + etcMm - peMm - dStarMm) / eta;
    }
}
