package ma.olivesmart.weather.application;

import java.time.LocalDate;

/**
 * Resultat du calcul agronomique pour un jour donne.
 *
 * @param day             jour concerne
 * @param et0Mm           evapotranspiration de reference (mm/jour)
 * @param kc              coefficient cultural de l'olivier
 * @param etcMm           evapotranspiration culturale (mm/jour)
 * @param effectiveRainMm pluie efficace (mm)
 */
public record Et0Result(
        LocalDate day,
        double et0Mm,
        double kc,
        double etcMm,
        double effectiveRainMm
) {
}
