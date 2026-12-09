package ma.olivesmart.common.domain.irrigation;

/** Raison d'un mode degrade, exposee dans le champ degradedReason du contrat REST. */
public enum DegradedReason {
    SENSOR_STALE,
    WEATHER_STALE,
    MODEL_DEGRADED
}
