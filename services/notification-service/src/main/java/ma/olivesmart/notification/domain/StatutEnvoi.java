package ma.olivesmart.notification.domain;

/** Cycle de vie d'un envoi. */
public enum StatutEnvoi {
    EN_ATTENTE,
    ENVOYE,
    ECHEC,
    ABANDONNE
}
