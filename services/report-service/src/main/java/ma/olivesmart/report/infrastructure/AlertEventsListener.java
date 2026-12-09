package ma.olivesmart.report.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.olivesmart.report.domain.AlertLogEntry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Projette {@code alert.raised} et {@code alert.acknowledged} dans le journal des alertes.
 *
 * <p>L'identifiant d'alerte sert de cle de rapprochement : la levee cree la ligne,
 * l'accuse de reception met a jour l'horodatage correspondant.</p>
 */
@Component
public class AlertEventsListener {

    private static final Logger log = LoggerFactory.getLogger(AlertEventsListener.class);

    public static final String QUEUE = "report.alert.events";

    private static final String RAISED = "alert.raised";
    private static final String ACKNOWLEDGED = "alert.acknowledged";

    private final ObjectMapper objectMapper;
    private final AlertLogRepository repository;

    public AlertEventsListener(ObjectMapper objectMapper, AlertLogRepository repository) {
        this.objectMapper = objectMapper;
        this.repository = repository;
    }

    @RabbitListener(queues = QUEUE)
    @Transactional
    public void onMessage(Message message) {
        Map<String, Object> event = readEvent(message);
        if (event == null) {
            return;
        }
        String eventType = asString(event.get("eventType"));
        Map<String, Object> payload = asMap(event.get("payload"));
        UUID alertId = asUuid(payload.get("alertId"));
        if (alertId == null) {
            log.warn("Alerte ignoree : identifiant manquant ({})", event.get("eventId"));
            return;
        }
        if (ACKNOWLEDGED.equals(eventType)) {
            acknowledge(alertId, payload, event);
        } else if (RAISED.equals(eventType) || eventType == null) {
            raise(alertId, payload, event);
        } else {
            log.debug("Type d'alerte {} non projete", eventType);
        }
    }

    private void raise(UUID alertId, Map<String, Object> payload, Map<String, Object> event) {
        UUID parcelId = firstUuid(payload.get("parcelId"), event.get("parcelId"));
        if (parcelId == null) {
            log.warn("Alerte {} ignoree : parcelle manquante", alertId);
            return;
        }
        AlertLogEntry entry = repository.findByAlertId(alertId).orElse(null);
        if (entry != null) {
            log.debug("Alerte {} deja projetee, levee ignoree", alertId);
            return;
        }
        Instant raisedAt = event.get("occurredAt") != null ? toInstant(event.get("occurredAt"), Instant.now())
                : Instant.now();
        repository.save(new AlertLogEntry(parcelId, alertId, asString(payload.get("severity")),
                asString(payload.get("code")), raisedAt));
    }

    private void acknowledge(UUID alertId, Map<String, Object> payload, Map<String, Object> event) {
        AlertLogEntry entry = repository.findByAlertId(alertId).orElse(null);
        Instant acknowledgedAt = toInstant(payload.get("acknowledgedAt"), null);
        if (acknowledgedAt == null) {
            acknowledgedAt = toInstant(event.get("occurredAt"), Instant.now());
        }
        if (entry == null) {
            UUID parcelId = firstUuid(payload.get("parcelId"), event.get("parcelId"));
            if (parcelId == null) {
                log.warn("Accuse de reception {} sans alerte connue ni parcelle, ignore", alertId);
                return;
            }
            log.debug("Accuse recu avant la levee de l'alerte {}, ligne creee", alertId);
            entry = new AlertLogEntry(parcelId, alertId, null, null, acknowledgedAt);
        }
        entry.acknowledge(acknowledgedAt);
        repository.save(entry);
    }

    private Map<String, Object> readEvent(Message message) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> event = objectMapper.readValue(
                    new String(message.getBody(), StandardCharsets.UTF_8), Map.class);
            return event;
        } catch (Exception ex) {
            log.error("Evenement d'alerte illisible, message rejete", ex);
            throw new IllegalArgumentException("Charge utile d'alerte invalide", ex);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    private static UUID firstUuid(Object primary, Object fallback) {
        UUID value = asUuid(primary);
        return value != null ? value : asUuid(fallback);
    }

    private static UUID asUuid(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return UUID.fromString(String.valueOf(value));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static Instant toInstant(Object value, Instant fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Instant.parse(String.valueOf(value));
        } catch (Exception ex) {
            return fallback;
        }
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}

