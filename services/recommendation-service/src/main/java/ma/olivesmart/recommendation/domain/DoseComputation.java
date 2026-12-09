package ma.olivesmart.recommendation.domain;

import java.util.List;

/**
 * Issue du calcul : dose finale, intervalle de confiance et drapeaux appliques.
 *
 * @param rawDoseMm    dose issue du predicteur, avant garde-fous
 * @param doseMm       dose finale apres garde-fous
 * @param intervalLow  borne basse de l'intervalle de confiance (mm)
 * @param intervalHigh borne haute de l'intervalle de confiance (mm)
 * @param flags        drapeaux de garde-fou, dans l'ordre d'application
 */
public record DoseComputation(
        double rawDoseMm,
        double doseMm,
        double intervalLow,
        double intervalHigh,
        List<String> flags
) {

    public DoseComputation {
        flags = List.copyOf(flags);
    }
}
