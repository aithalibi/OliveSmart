package ma.olivesmart.recommendation.infrastructure;

import java.time.Duration;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import ma.olivesmart.recommendation.config.RecommendationProperties;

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

    public HttpSensorAdapter(WebClient.Builder builder, RecommendationProperties properties) {
        this.client = builder.baseUrl(properties.getSensorBaseUrl()).build();
        this.timeoutMs = properties.getRequestTimeoutMs();
    }

    @Override
    public ProbeSnapshot fetch(UUID parcelId) {
        try {
            String body = client.get()
                    .uri("/api/v1/sensors/parcels/{id}/freshness", parcelId)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofMillis(timeoutMs))
                    .onErrorResume(e -> Mono.empty())
                    .block();

            if (body == null || body.isBlank()) {
                return ProbeSnapshot.unavailable();
            }
            JsonNode root = new ObjectMapper().readTree(body);
            boolean stale = root.path("anyStale").asBoolean(true);
            return new ProbeSnapshot(meanHumidity(root), stale);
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
}
