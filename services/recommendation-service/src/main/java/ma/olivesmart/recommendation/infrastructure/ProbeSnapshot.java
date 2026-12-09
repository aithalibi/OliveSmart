package ma.olivesmart.recommendation.infrastructure;

/**
 * Instantane des sondes d'une parcelle.
 *
 * @param meanHumidityPct humidite moyenne (%), null si aucune mesure exploitable
 * @param stale           vrai si les releves sont trop anciens ou absents
 */
public record ProbeSnapshot(Double meanHumidityPct, boolean stale) {

    public static ProbeSnapshot unavailable() {
        return new ProbeSnapshot(null, true);
    }

    public static ProbeSnapshot fresh(double humidityPct) {
        return new ProbeSnapshot(humidityPct, false);
    }
}
