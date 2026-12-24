package ma.olivesmart.farm.domain;

/**
 * Provenance d'une valeur de mesure ou de prevision.
 *
 * <p>{@link #OBSERVED} signale une valeur issue d'une station ou d'une sonde
 * reelle ; {@link #ESTIMATED} signale le generateur climatologique du MVP. Les
 * vues exposees au front doivent toujours porter cette information : une
 * prevision estimee ne doit jamais etre presentee comme une observation.</p>
 */
public enum MeasureSource {
    OBSERVED,
    ESTIMATED,
    MANUAL
}
