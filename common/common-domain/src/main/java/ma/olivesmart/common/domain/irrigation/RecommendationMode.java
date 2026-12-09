package ma.olivesmart.common.domain.irrigation;

/** Mode d'inference demande par le client sur POST /api/v1/recommendations. */
public enum RecommendationMode {
    /** Meilleur modele pour l'horizon demande (LSTM a 3 et 7 j, TCN a 14 j). */
    PRECISION,
    /** Modele le plus rapide (hybride FAO-56 + boosting residuel). */
    LOW_LATENCY,
    /** Modele interpretable (garde le FAO-56 explicite + valeurs de Shapley). */
    EXPLAINABLE
}
