package ma.olivesmart.alert.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.olivesmart.alert.application.AlertService;
import ma.olivesmart.alert.config.AlertMessagingConfig;
import ma.olivesmart.alert.domain.Severity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

/**
 * Consommateur des evenements de recommandation.
 *
 * <p>La charge utile est lue comme une {@code Map} : aucun type du service
 * recommendation-service ne fuit ici, le couplage reste limite au contrat
 * JSON du {@code DomainEvent}. Les doses plafonnees declenchent une alerte
 * {@code WARNING} tracee par le code {@code DOSE_CAPPED}.</p>
 */
@Component
public class RecommendationEventsListener {

    private static final Logger log = LoggerFactory.getLogger(RecommendationEventsListener.class);

    static final String DOSE_CAPPED_CODE = "DOSE_CAPPED";
    static final String ROUTING_DOSE_CAPPED = "dose.capped";

    private final AlertService alertService;
    private final ObjectMapper objectMapper;

    public RecommendationEventsListener(AlertService alertService, ObjectMapper objectMapper) {
        this.alertService = alertService;
        this.objectMapper = objectMapper;
    }

    @RabbitListener(queues = AlertMessagingConfig.RECOMMENDATION_FORWARDING_QUEUE)
    public void onRecommendationEvent(Message message) {
        String routingKey = message.getMessageProperties().getReceivedRoutingKey();
        Map<String, Object> event = readEvent(message);
        if (event == null) {
            return;
        }
        if (ROUTING_DOSE_CAPPED.equals(routingKey)) {
            handleDoseCapped(event);
        } else {
            log.debug("Evenement de recommandation ignore, cle {} ", routingKey);
        }
    }

    private void handleDoseCapped(Map<String, Object> event) {
        UUID parcelId = parcelId(event);
        if (parcelId == null) {
            log.warn("Evenement dose.capped sans parcelId, ignore");
            return;
        }
        if (alertService.exists(parcelId, DOSE_CAPPED_CODE)) {
            log.debug("Alerte DOSE_CAPPED deja presente pour la parcelle {}", parcelId);
            return;
        }
        String message = buildMessage(payload(event));
        String correlationId = asText(event.get("correlationId"));
        alertService.raise(parcelId, Severity.WARNING, DOSE_CAPPED_CODE, message);
        log.info("Alerte DOSE_CAPPED levee pour la parcelle {} (correlation {})", parcelId, correlationId);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> readEvent(Message message) {
        try {
            JsonNode node = objectMapper.readTree(message.getBody());
            Map<String, Object> event = objectMapper.convertValue(node, Map.class);
            if (event == null || event.isEmpty()) {
                log.warn("Message de recommandation vide, ignore");
                return null;
            }
            return event;
        } catch (IOException ex) {
            log.error("Message de recommandation illisible, ignore", ex);
            return null;
        }
    }

    private static UUID parcelId(Map<String, Object> event) {
        Object raw = event.get("parcelId");
        if (raw == null) {
            Map<String, Object> payload = payload(event);
            raw = payload.get("parcelId");
        }
        return parseUuid(raw);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> payload(Map<String, Object> event) {
        Object raw = event.get("payload");
        return raw instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    private static String buildMessage(Map<String, Object> payload) {
        String rawDose = asText(payload.get("rawDoseMm"));
        String cappedDose = asText(payload.get("cappedDoseMm"));
        if (rawDose != null && cappedDose != null) {
            return "Dose recommandee plafonnee : " + cappedDose + " mm au lieu de " + rawDose + " mm";
        }
        return "Dose recommandee plafonnee par les garde-fous agronomiques";
    }

    private static String asText(Object value) {
        return value == null ? null : value.toString();
    }

    private static UUID parseUuid(Object value) {
        if (!(value instanceof String text) || text.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(text.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
