package ma.olivesmart.common.domain.irrigation;

/** Issue de l'evaluation d'une regle de securite. */
public enum ResultatRegle {
    /** Regle satisfaite, aucun effet sur la dose. */
    PASSEE,
    /** Regle non satisfaite : la recommandation est bloquee. */
    BLOQUANTE,
    /** Regle declenchee : la dose a ete ajustee. */
    AJUSTEE
}
