package ma.olivesmart.prediction.domain;

/** Cycle de vie d'une version de modele. */
public enum StatutVersion {
    /** Entrainee, non encore retenue en production. */
    CANDIDATE,
    /** Version de production, servie par defaut. */
    PROMUE,
    /** Version retiree du service. */
    ARCHIVEE
}
