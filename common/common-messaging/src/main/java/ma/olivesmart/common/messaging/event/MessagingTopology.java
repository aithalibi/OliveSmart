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

    public static final String FARM_EXCHANGE = "farm.events";
    public static final String WEATHER_EXCHANGE = "weather.events";
    public static final String SENSOR_EXCHANGE = "sensor.events";
    public static final String IRRIGATION_EXCHANGE = "irrigation.events";
    public static final String ANALYTICS_EXCHANGE = "analytics.events";

    public static final String DEAD_LETTER_EXCHANGE = "olivesmart.dlx";
    public static final String DEAD_LETTER_QUEUE = "olivesmart.dlq";

    public static final String PKG_PARCEL = "ma.olivesmart.event.parcel";
    public static final String PKG_RECOMMENDATION = "ma.olivesmart.event.recommendation";
    public static final String PKG_ALERT = "ma.olivesmart.event.alert";
    public static final String PKG_MODEL = "ma.olivesmart.event.model";
    public static final String PKG_AUTH = "ma.olivesmart.event.auth";
    public static final String PKG_FARM = "ma.olivesmart.event.farm";
    public static final String PKG_WEATHER = "ma.olivesmart.event.weather";
    public static final String PKG_SENSOR = "ma.olivesmart.event.sensor";
    public static final String PKG_IRRIGATION = "ma.olivesmart.event.irrigation";
    public static final String PKG_ANALYTICS = "ma.olivesmart.event.analytics";

    private MessagingTopology() {
    }
}
