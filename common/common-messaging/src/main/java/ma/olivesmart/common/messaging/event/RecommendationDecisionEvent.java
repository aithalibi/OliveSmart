package ma.olivesmart.common.messaging.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Decision d'un agronome sur une recommandation d'irrigation.
 *
 * <p>Publie sur {@code irrigation.recommandation.validee} (VALIDEE/MODIFIEE) ou
 * {@code irrigation.recommandation.rejetee} (REJETEE) des qu'une recommandation
 * quitte l'etat {@code EN_ATTENTE_VALIDATION}.</p>
 *
 * @param eventId          identifiant de l'evenement, pour dedupliquer cote consommateur
 * @param recommandationId recommandation concernee
 * @param parcelId         parcelle concernee
 * @param decision         VALIDEE, MODIFIEE ou REJETEE
 * @param doseMm           dose retenue apres decision
 * @param agronomeId       identite du decideur
 * @param commentaire      justification eventuelle, peut etre nulle
 * @param decidedAt        horodatage de la decision
 */
public record RecommendationDecisionEvent(
        UUID eventId,
        UUID recommandationId,
        UUID parcelId,
        String decision,
        double doseMm,
        UUID agronomeId,
        String commentaire,
        Instant decidedAt) {

    /** Nom du type d'evenement, utilise dans l'en-tete AMQP {@code type}. */
    public static final String TYPE = "irrigation.recommandation.decision";
}
