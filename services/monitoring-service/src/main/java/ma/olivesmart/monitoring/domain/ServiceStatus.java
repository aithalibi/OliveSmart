package ma.olivesmart.monitoring.domain;

/** Etats possibles d'un battement de coeur. */
public enum ServiceStatus {

    UP,
    DEGRADED,
    DOWN;

    public static ServiceStatus parse(String raw, ServiceStatus fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return ServiceStatus.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }
}
