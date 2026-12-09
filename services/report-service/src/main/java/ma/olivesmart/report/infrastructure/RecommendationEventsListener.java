package ma.olivesmart.report.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.olivesmart.common.domain.irrigation.IrrigationConstants;
import ma.olivesmart.report.domain.IrrigationLogEntry;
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
 * Projette {@code recommendation.issued} dans le journal d'irrigation.
 *
 * <p>La charge utile est relue en {@link Map} pour eviter tout couplage binaire avec
 * les classes d'evenement des autres services. Les messages deja projetes sont ignores
 * (idempotence sur {@code recommendationId}).</p>
 */
@Component
public class RecommendationEventsListener {

    private static final Logger log = LoggerFactory.getLogger(RecommendationEventsListener.class);

    public static final String QUEUE = "report.recommendation.events";

    private final ObjectMapper objectMapper;
    private final IrrigationLogRepository repository;

    public RecommendationEventsListener(ObjectMapper objectMapper, IrrigationLogRepository repository) {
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
        Map<String, Object> payload = asMap(event.get("payload"));
        UUID recommendationId = asUuid(payload.get("recommendationId"));
        UUID parcelId = firstUuid(payload.get("parcelId"), event.get("parcelId"));
        if (recommendationId == null || parcelId == null) {
            log.warn("Recommandation ignoree : identifiants manquants ({})", event.get("eventId"));
            return;
        }
        if (repository.existsByRecommendationId(recommendationId)) {
            log.debug("Recommandation {} deja projetee, message ignore", recommendationId);
            return;
        }
        Instant issuedAt = asInstant(event.get("occurredAt"));
        double doseMm = asDouble(payload.get("doseMm"));
        IrrigationLogEntry entry = new IrrigationLogEntry(
                parcelId,
                recommendationId,
                issuedAt,
                (int) asDouble(payload.get("horizonDays")),
                doseMm,
                doseMm * IrrigationConstants.MM_TO_M3_PER_HA,
                asString(payload.get("modelCode")),
                asString(payload.get("modelVersion")),
                asString(payload.get("reliability")));
        repository.save(entry);
    }

    private Map<String, Object> readEvent(Message message) {
        try {
            byte[] body = message.getBody();
            @SuppressWarnings("unchecked")
            Map<String, Object> event = objectMapper.readValue(new String(body, StandardCharsets.UTF_8), Map.class);
            return event;
        } catch (Exception ex) {
            log.error("Evenement de recommandation illisible, message rejete", ex);
            throw new IllegalArgumentException("Charge utile de recommandation invalide", ex);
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

    private static Instant asInstant(Object value) {
        if (value == null) {
            return Instant.now();
        }
        try {
            return Instant.parse(String.valueOf(value));
        } catch (Exception ex) {
            return Instant.now();
        }
    }

    private static double asDouble(Object value) {
        return value instanceof Number number ? number.doubleValue() : 0.0;
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
