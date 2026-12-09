package ma.olivesmart.recommendation.infrastructure;

/**
 * Instantane d'une parcelle.
 *
 * @param known          vrai si parcel-service a repondu (que la parcelle existe ou non)
 * @param exists         vrai si la parcelle existe
 * @param areaHa         surface en hectares
 * @param waterQuotaM3Ha quota annuel en m3/ha, null si non renseigne
 */
public record ParcelSnapshot(boolean known, boolean exists, double areaHa, Double waterQuotaM3Ha) {

    /** Aucune reponse de parcel-service : l'etat de la parcelle est indetermine. */
    public static ParcelSnapshot unavailable() {
        return new ParcelSnapshot(false, false, 0.0, null);
    }

    /** parcel-service a repondu qu'aucune parcelle ne porte cet identifiant. */
    public static ParcelSnapshot notFound() {
        return new ParcelSnapshot(true, false, 0.0, null);
    }

    /** Parcelle connue. */
    public static ParcelSnapshot of(double areaHa, Double waterQuotaM3Ha) {
        return new ParcelSnapshot(true, true, areaHa, waterQuotaM3Ha);
    }
}
