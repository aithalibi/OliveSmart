package ma.olivesmart.common.domain.irrigation;

import java.util.List;

/**
 * Resultat de l'application des garde-fous : dose finale et drapeaux declenches.
 *
 * @param doseMm   dose nette apres regles, en millimetres
 * @param flags    liste ordonnee des regles appliquees (vide si aucune)
 */
public record DoseOutcome(double doseMm, List<DoseRuleFlag> flags) {

    public DoseOutcome {
        flags = List.copyOf(flags);
    }

    public double doseM3PerHa() {
        return doseMm * IrrigationConstants.MM_TO_M3_PER_HA;
    }

    public boolean wasCapped() {
        return flags.contains(DoseRuleFlag.PLAFOND_DEBIT_SYSTEME);
    }

    public boolean isNegligible() {
        return doseMm == 0.0;
    }
}
