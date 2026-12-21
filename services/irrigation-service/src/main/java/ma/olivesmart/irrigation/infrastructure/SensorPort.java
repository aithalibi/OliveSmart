package ma.olivesmart.irrigation.infrastructure;

import java.util.UUID;

/** Port de lecture de l'etat des sondes d'une parcelle. */
public interface SensorPort {

    /**
     * Etat des sondes d'une parcelle.
     *
     * @param parcelId parcelle ciblee
     * @return instantane des sondes, jamais null
     */
    ProbeSnapshot fetch(UUID parcelId);
}
