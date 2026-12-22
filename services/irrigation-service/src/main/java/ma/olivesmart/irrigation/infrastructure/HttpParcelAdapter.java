package ma.olivesmart.irrigation.infrastructure;

import java.time.Duration;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import ma.olivesmart.irrigation.config.IrrigationProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/** Lecture des parcelles aupres de farm-service, tolerante aux pannes. */
@Component
public class HttpParcelAdapter implements ParcelPort {

    private static final Logger log = LoggerFactory.getLogger(HttpParcelAdapter.class);

    private final WebClient client;
    private final long timeoutMs;
    private final Double defaultQuota;
    private final IrrigationProperties properties;
    private final ObjectMapper mapper = new ObjectMapper();

    public HttpParcelAdapter(WebClient.Builder builder, IrrigationProperties properties) {
        this.client = builder.baseUrl(properties.getFarmBaseUrl()).build();
        this.timeoutMs = properties.getRequestTimeoutMs();
        this.defaultQuota = properties.getDefaultQuotaM3Ha();
        this.properties = properties;
    }

    @Override
    public ParcelSnapshot fetch(UUID parcelId) {
        try {
            String body = get("/api/v1/parcels/{id}", parcelId);
            if (body == null || body.isBlank()) {
                return ParcelSnapshot.unavailable();
            }
            JsonNode root = mapper.readTree(body);
            return ParcelSnapshot.of(root.path("areaHa").asDouble(0.0), defaultQuota);
        } catch (Exception e) {
            log.warn("farm-service injoignable pour {} : {}", parcelId, e.toString());
            return ParcelSnapshot.unavailable();
        }
    }

    @Override
    public ParcelContext context(UUID parcelId) {
        try {
            String body = get("/api/v1/parcels/{id}/context", parcelId);
            if (body == null || body.isBlank()) {
                return null;
            }
            JsonNode root = mapper.readTree(body);
            JsonNode agronomist = root.path("agronomistId");
            return new ParcelContext(parcelId,
                    root.path("parcelName").asText(null),
                    root.path("areaHa").asDouble(0.0),
                    root.path("tawMm").asDouble(0.0),
                    root.path("rawMm").asDouble(0.0),
                    root.path("kc").asDouble(1.0),
                    root.path("dStarMm").asDouble(20.0),
                    root.path("eta").asDouble(0.9),
                    agronomist.isNull() || agronomist.isMissingNode()
                            ? null
                            : UUID.fromString(agronomist.asText()));
        } catch (Exception e) {
            log.warn("Contexte agronomique indisponible pour {} : {}", parcelId, e.toString());
            return null;
        }
    }

    private String get(String uri, UUID parcelId) {
        return ServiceHeaders.withServiceIdentity(
                        client.get().uri(uri, parcelId), properties)
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofMillis(timeoutMs))
                .onErrorResume(e -> reactor.core.publisher.Mono.empty())
                .block();
    }
}
