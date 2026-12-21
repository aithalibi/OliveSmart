package ma.olivesmart.common.domain.irrigation;

/** Regles de securite applicables a une recommandation. */
public enum CodeRegleSecurite {
    /** Sonde sans mesure depuis plus de 3 jours : la recommandation est bloquee. */
    SONDE_PERIMEE,
    /** Dose superieure au plafond 9 mm/j x horizon. */
    PLAFOND_DOSE,
    /** Dose necessitant la validation d'un agronome. */
    VALIDATION_HUMAINE
}
