package ma.olivesmart.common.domain.irrigation;

/** Mode de calcul retenu pour une recommandation. */
public enum ModeCalcul {
    /** Modele de prediction nominal. */
    NOMINAL,
    /** Mode degrade : bilan hydrique FAO-56 recalibre par la sonde. */
    DEGRADE_FAO_SONDE
}
