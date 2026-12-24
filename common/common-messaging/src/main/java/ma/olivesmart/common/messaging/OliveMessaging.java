package ma.olivesmart.common.messaging;

/**
 * Topologie RabbitMQ du bus d'evenements metier OliveSmart.
 *
 * <p>Un exchange topic unique porte tous les evenements, avec une cle de routage
 * de la forme {@code <domaine>.<entite>.<action>} ({@code irrigation.recommandation.validee}).
 * Les consommateurs declarent leur propre file et la lient avec un motif, ce qui
 * permet d'ajouter un consommateur sans toucher aux producteurs.</p>
 */
public final class OliveMessaging {

    /** Exchange topic principal ; durable, jamais auto-supprime. */
    public static final String EXCHANGE = "olivesmart.events";

    /** Suffixe commun a toutes les cles de routage. */
    public static final String ROUTING_PREFIX = "irrigation.recommandation.";

    /** Recommandation validee ou modifiee par un agronome. */
    public static final String ROUTING_VALIDEE = ROUTING_PREFIX + "validee";

    /** Recommandation rejetee par un agronome. */
    public static final String ROUTING_REJETEE = ROUTING_PREFIX + "rejetee";

    /** Motif couvrant toutes les decisions de recommandation. */
    public static final String ROUTING_DECISION_PATTERN = ROUTING_PREFIX + "*";

    /** File d'audit des decisions de recommandation. */
    public static final String QUEUE_DECISIONS = "olivesmart.irrigation.decisions";

    /** File d'audit des irrigations declarees sur le terrain. */
    public static final String QUEUE_APPLICATIONS = "olivesmart.irrigation.applications";

    /** Cle de routage d'une irrigation declaree. */
    public static final String ROUTING_APPLIQUEE = "irrigation.application.declaree";

    private OliveMessaging() {
        // constantes uniquement
    }

    /**
     * Cle de routage correspondant a une decision de recommandation.
     *
     * @param decision nom de la decision metier (VALIDEE, MODIFIEE, REJETEE)
     * @return cle de routage, ou celle de {@code REJETEE} pour une decision inconnue
     */
    public static String routingKeyForDecision(String decision) {
        return "VALIDEE".equals(decision) || "MODIFIEE".equals(decision)
                ? ROUTING_VALIDEE
                : ROUTING_REJETEE;
    }
}
