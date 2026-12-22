package ma.olivesmart.irrigation.infrastructure;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import ma.olivesmart.irrigation.config.IrrigationProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import reactor.core.publisher.Mono;

/**
 * Lecture de l'humidite des sondes aupres de sensor-service.
 *
 * <p>Le port est volontairement independant du transport : un echec renvoie un
 * {@link ProbeSnapshot} marque comme perime plutot que de lever une exception.</p>
 */
@Component
public class HttpSensorAdapter implements SensorPort {

    private static final Logger log = LoggerFactory.getLogger(HttpSensorAdapter.class);

    private final WebClient client;
    private final long timeoutMs;
    private final IrrigationProperties properties;

    public HttpSensorAdapter(WebClient.Builder builder, IrrigationProperties properties) {
        this.client = builder.baseUrl(properties.getSensorBaseUrl()).build();
        this.timeoutMs = properties.getRequestTimeoutMs();
        this.properties = properties;
    }

    @Override
    public ProbeSnapshot fetch(UUID parcelId) {
        try {
            String body = ServiceHeaders.withServiceIdentity(
                            client.get().uri("/api/v1/sensors/parcels/{id}/freshness", parcelId), properties)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofMillis(timeoutMs))
                    .onErrorResume(e -> Mono.empty())
                    .block();

            if (body == null || body.isBlank()) {
                return ProbeSnapshot.unavailable();
            }
            JsonNode root = new ObjectMapper().readTree(body);
            Double mean = meanHumidity(root);
            if (mean == null) {
                return ProbeSnapshot.unavailable();
            }
            return ProbeSnapshot.fresh(mean, mostRecentMeasuredAt(root), latestSensorId(root));
        } catch (Exception e) {
            log.warn("sensor-service injoignable pour {} : {}", parcelId, e.toString());
            return ProbeSnapshot.unavailable();
        }
    }

    /**
     * Moyenne des humidites des sondes, ou null si aucune mesure numerique.
     * Le contrat de freshness expose une liste de sondes et non une moyenne
     * precalculee : le calcul reste donc ici plutot que chez l'amont.
     */
    private static Double meanHumidity(JsonNode root) {
        JsonNode sensors = root.path("sensors");
        if (!sensors.isArray()) {
            return null;
        }
        double sum = 0.0;
        int count = 0;
        for (JsonNode sensor : sensors) {
            JsonNode humidity = sensor.path("humidityPct");
            if (humidity.isNumber()) {
                sum += humidity.asDouble();
                count++;
            }
        }
        return count == 0 ? null : sum / count;
    }

    /** Horodatage de la mesure la plus recente parmi les sondes joignables. */
    private static Instant mostRecentMeasuredAt(JsonNode root) {
        Instant latest = null;
        JsonNode sensors = root.path("sensors");
        if (!sensors.isArray()) {
            return null;
        }
        for (JsonNode sensor : sensors) {
            String value = sensor.path("lastMeasuredAt").asText(null);
            if (value == null) {
                continue;
            }
            try {
                Instant parsed = Instant.parse(value);
                if (latest == null || parsed.isAfter(latest)) {
                    latest = parsed;
                }
            } catch (DateTimeParseException ignored) {
                // horodatage illisible : sonde ignoree pour l'age du releve
            }
        }
        return latest;
    }

    /** Sonde a l'origine du releve le plus recent. */
    private static UUID latestSensorId(JsonNode root) {
        UUID latestId = null;
        Instant latest = null;
        JsonNode sensors = root.path("sensors");
        if (!sensors.isArray()) {
            return null;
        }
        for (JsonNode sensor : sensors) {
            String value = sensor.path("lastMeasuredAt").asText(null);
            if (value == null) {
                continue;
            }
            try {
                Instant parsed = Instant.parse(value);
                if (latest == null || parsed.isAfter(latest)) {
                    latest = parsed;
                    latestId = UUID.fromString(sensor.path("sensorId").asText());
                }
            } catch (RuntimeException ignored) {
                // identifiant ou horodatage invalide : sonde ignoree
            }
        }
        return latestId;
    }
}
