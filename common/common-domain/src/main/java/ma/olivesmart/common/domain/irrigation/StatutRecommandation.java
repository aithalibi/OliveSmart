package ma.olivesmart.common.domain.irrigation;

/** Cycle de vie d'une recommandation d'irrigation. */
public enum StatutRecommandation {
    /** Calculee et diffusable, aucune validation humaine requise. */
    GENEREE,
    /** Bloquee par une regle de securite : aucune dose exploitable. */
    BLOQUEE,
    /** Dose proposee, en attente de la decision d'un agronome. */
    EN_ATTENTE_VALIDATION,
    /** Validee telle quelle par l'agronome. */
    VALIDEE,
    /** Validee apres ajustement de la dose par l'agronome. */
    MODIFIEE,
    /** Rejetee par l'agronome. */
    REJETEE,
    /** Perimee avant decision. */
    EXPIREE,
    /** Irrigation declaree appliquee par l'exploitant. */
    APPLIQUEE
}
