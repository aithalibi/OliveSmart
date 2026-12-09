package ma.olivesmart.common.messaging.event;

/**
 * Noms des echanges, files et cles de routage.
 *
 * <p>Topologie du PDF (T2.13) : chaque domaine publie sur son echange de type
 * topic, et un echange fanout diffuse les changements de modele a tous les
 * consommateurs interesses.</p>
 */
public final class MessagingTopology {

    public static final String PARCEL_EXCHANGE = "parcel.events";
    public static final String RECOMMENDATION_EXCHANGE = "recommendation.events";
    public static final String ALERT_EXCHANGE = "alert.events";
    public static final String MODEL_EXCHANGE = "model.events";
    public static final String AUTH_EXCHANGE = "auth.events";

    public static final String DEAD_LETTER_EXCHANGE = "olivesmart.dlx";
    public static final String DEAD_LETTER_QUEUE = "olivesmart.dlq";

    public static final String PKG_PARCEL = "ma.olivesmart.event.parcel";
    public static final String PKG_RECOMMENDATION = "ma.olivesmart.event.recommendation";
    public static final String PKG_ALERT = "ma.olivesmart.event.alert";
    public static final String PKG_MODEL = "ma.olivesmart.event.model";
    public static final String PKG_AUTH = "ma.olivesmart.event.auth";

    private MessagingTopology() {
    }
}
