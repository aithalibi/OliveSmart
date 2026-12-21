package ma.olivesmart.irrigation.infrastructure;

import java.util.UUID;

/** Port de lecture des caracteristiques d'une parcelle. */
public interface ParcelPort {

    /**
     * Caracteristiques utiles au calcul de dose.
     *
     * @param parcelId parcelle ciblee
     * @return instantane de la parcelle ; indisponible si farm-service ne repond pas
     */
    ParcelSnapshot fetch(UUID parcelId);

    /**
     * Contexte agronomique complet (profil + agronome affecte).
     *
     * @param parcelId parcelle ciblee
     * @return contexte, ou null si indisponible
     */
    ParcelContext context(UUID parcelId);
}
