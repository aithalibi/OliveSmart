package ma.olivesmart.monitoring.domain;

import java.util.UUID;

/**
 * Vue de la couverture de donnees d'une parcelle.
 *
 * @param parcelId    parcelle concernee
 * @param sensorFresh des mesures de capteurs ont ete recues recemment
 * @param weatherFresh une meteo a ete recue recemment
 * @param degraded    la parcelle manque d'au moins une source de donnees
 * @param reason      explication lisible lorsque la parcelle est degradee, sinon {@code null}
 */
public record CoverageSnapshot(UUID parcelId, boolean sensorFresh, boolean weatherFresh,
                               boolean degraded, String reason) {
}
