package ma.olivesmart.irrigation.infrastructure;

import java.util.UUID;

/**
 * Contexte agronomique d'une parcelle, fourni par farm-service sur
 * {@code /api/v1/parcels/{id}/context}.
 *
 * @param parcelId     parcelle concernee
 * @param areaHa       surface en hectares
 * @param tawMm        reserve utile (mm)
 * @param rawMm        reserve facilement utilisable (mm)
 * @param kc           coefficient cultural
 * @param dStarMm      seuil de declenchement (mm)
 * @param eta          efficience d'application
 * @param agronomistId agronome en charge, null si aucune affectation en cours
 */
public record ParcelContext(UUID parcelId, String parcelName, double areaHa, double tawMm, double rawMm, double kc,
                            double dStarMm, double eta, UUID agronomistId) {
}
