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

/** Lecture des parcelles aupres de parcel-service, tolerante aux pannes. */
@Component
public class HttpParcelAdapter implements ParcelPort {

    private static final Logger log = LoggerFactory.getLogger(HttpParcelAdapter.class);

    private final WebClient client;
    private final long timeoutMs;
    private final Double defaultQuota;

    public HttpParcelAdapter(WebClient.Builder builder, RecommendationProperties properties) {
        this.client = builder.baseUrl(properties.getParcelBaseUrl()).build();
        this.timeoutMs = properties.getRequestTimeoutMs();
        this.defaultQuota = properties.getDefaultQuotaM3Ha();
    }

    @Override
    public ParcelSnapshot fetch(UUID parcelId) {
        try {
            String body = client.get()
                    .uri("/api/v1/parcels/{id}", parcelId)
                    .retrieve()
                    .onStatus(status -> status.value() == 404,
                            response -> response.bodyToMono(String.class)
                                    .defaultIfEmpty("")
                                    .flatMap(b -> reactor.core.publisher.Mono.error(
                                            new ParcelMissingException(parcelId))))
                    .bodyToMono(String.class)
                    .timeout(Duration.ofMillis(timeoutMs))
                    .onErrorResume(ParcelMissingException.class, e -> {
                        throw e;
                    })
                    .onErrorResume(e -> Mono.empty())
                    .block();

            if (body == null || body.isBlank()) {
                return ParcelSnapshot.unavailable();
            }
            JsonNode root = new ObjectMapper().readTree(body);
            double areaHa = root.path("areaHa").asDouble(0.0);
            // Le contrat parcelle n'expose pas de quota : il provient des
            // reglages tant que parcel-service ne le publie pas.
            return ParcelSnapshot.of(areaHa, defaultQuota);
        } catch (ParcelMissingException e) {
            log.debug("Parcelle inconnue de parcel-service : {}", parcelId);
            return ParcelSnapshot.notFound();
        } catch (Exception e) {
            log.warn("parcel-service injoignable pour {} : {}", parcelId, e.toString());
            return ParcelSnapshot.unavailable();
        }
    }

    /** Signale une reponse 404 explicite de parcel-service. */
    static final class ParcelMissingException extends RuntimeException {
        ParcelMissingException(UUID parcelId) {
            super("Parcelle inconnue : " + parcelId);
        }
    }
}
