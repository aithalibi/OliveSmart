package ma.olivesmart.recommendation.infrastructure;

import java.util.UUID;

/** Port de lecture des caracteristiques d'une parcelle. */
public interface ParcelPort {

    /**
     * Caracteristiques utiles au calcul de dose.
     *
     * @param parcelId parcelle ciblee
     * @return instantane de la parcelle ; {@link ParcelSnapshot#unknown()} si indisponible
     */
    ParcelSnapshot fetch(UUID parcelId);
}
