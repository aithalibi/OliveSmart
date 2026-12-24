package ma.olivesmart.common.messaging.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Irrigation effectivement declaree par un exploitant.
 *
 * <p>Publie sur {@code irrigation.application.declaree} apres persistance : le
 * volume reellement apporte peut alors etre compare a la dose recommandee.</p>
 *
 * @param eventId          identifiant de l'evenement
 * @param applicationId    irrigation appliquee persistee
 * @param parcelId         parcelle concernee
 * @param recommandationId recommandation suivie, peut etre nulle
 * @param debut            debut de l'irrigation
 * @param dureeMin         duree en minutes
 * @param debitM3h         debit en m3/h
 * @param volumeM3         volume total apporte
 * @param mmEquivalent     lame d'eau equivalente en millimetres
 * @param declareePar      identite du declarant
 */
public record IrrigationApplicationEvent(
        UUID eventId,
        UUID applicationId,
        UUID parcelId,
        UUID recommandationId,
        Instant debut,
        int dureeMin,
        double debitM3h,
        double volumeM3,
        double mmEquivalent,
        UUID declareePar) {

    /** Nom du type d'evenement, utilise dans l'en-tete AMQP {@code type}. */
    public static final String TYPE = "irrigation.application.declaree";
}
