package ma.olivesmart.common.domain.irrigation;

/** Drapeaux de garde-fou renvoyes avec chaque recommandation. */
public enum DoseRuleFlag {
    /** La dose brute du modele a ete reduite a maxMmPerDay x horizon. */
    PLAFOND_DEBIT_SYSTEME,
    /** Pluie prevue >= seuil : dose reduite de moitie. */
    PLUIE_PREVUE_DOSE_REDUITE,
    /** Quota annuel ou mensuel atteint sur la parcelle. */
    QUOTA_EAU_ATTEINT,
    /** Dose finale sous le minimum : ramenee a zero. */
    DOSE_NEGLIGEABLE
}
