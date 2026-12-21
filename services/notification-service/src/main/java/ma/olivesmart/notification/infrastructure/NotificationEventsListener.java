package ma.olivesmart.notification.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.olivesmart.notification.application.NotificationService;
import ma.olivesmart.notification.config.NotificationMessagingConfig;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Consommateur des alertes du bus.
 *
 * <p>La charge utile est lue comme un arbre JSON : aucun type d'un service
 * emetteur ne fuit ici, le couplage reste limite au contrat d'evenement.</p>
 */
@Component
public class NotificationEventsListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationEventsListener.class);

    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;

    public NotificationEventsListener(NotificationService notificationService,
                                      ObjectMapper objectMapper) {
        this.notificationService = notificationService;
        this.objectMapper = objectMapper;
    }

    @RabbitListener(queues = NotificationMessagingConfig.NOTIFICATION_QUEUE)
    public void onMessage(Message message) {
        String routingKey = message.getMessageProperties().getReceivedRoutingKey();
        JsonNode payload = readPayload(message);
        if (payload == null) {
            return;
        }
        switch (routingKey) {
            case NotificationMessagingConfig.ROUTING_AWAITING_VALIDATION ->
                    notificationService.handle("recommendationAwaitingValidation",
                            uuid(payload, "parcelId"), "INFO",
                            "Recommandation a valider",
                            "Une recommandation attend la validation d'un agronome.",
                            variables("dose", text(payload, "doseMm")));
            case NotificationMessagingConfig.ROUTING_PROBE_STALE ->
                    notificationService.handle("probeStale", uuid(payload, "parcelId"), "CRITICAL",
                            "Sonde indisponible",
                            "La sonde n'a rien transmis depuis plus de 3 jours.",
                            variables("jours", text(payload, "ageDays")));
            case NotificationMessagingConfig.ROUTING_QUALITY_DEGRADED ->
                    notificationService.handle("qualityDegraded", null, "WARNING",
                            "Qualite du modele degradee",
                            "Les indicateurs du modele depassent les seuils.",
                            variables("modele", text(payload, "modelCode"),
                                    "metrique", text(payload, "metric"),
                                    "valeur", text(payload, "value"),
                                    "seuil", text(payload, "threshold")));
            default -> log.debug("Evenement {} ignore par le service de notification", routingKey);
        }
    }

    private JsonNode readPayload(Message message) {
        try {
            JsonNode root = objectMapper.readTree(message.getBody());
            JsonNode payload = root.get("payload");
            return payload == null || payload.isNull() ? root : payload;
        } catch (IOException ex) {
            log.error("Message de notification illisible, ignore", ex);
            return null;
        }
    }

    private static Map<String, String> variables(String... pairs) {
        Map<String, String> values = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            if (pairs[i + 1] != null) {
                values.put(pairs[i], pairs[i + 1]);
            }
        }
        return values;
    }

    private static UUID uuid(JsonNode node, String field) {
        String raw = text(node, field);
        if (raw == null) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
