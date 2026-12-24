package ma.olivesmart.irrigation.infrastructure.ml;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import ma.olivesmart.irrigation.config.IrrigationProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.reactive.function.client.WebClient;

import reactor.core.publisher.Mono;

/**
 * Client HTTP du worker Python {@code ml-inference-service} (artefacts OLV-3).
 *
 * <p>Toute panne (service arrete, 5xx, timeout, reponse illisible) se traduit par
 * un {@link Optional#empty()} : l'appelant retombe alors sur le bilan hydrique
 * FAO-56 et la recommandation est marquee degradee. Le worker ne leve jamais,
 * ce qui garantit qu'une indisponibilite ML ne casse pas le parcours metier.</p>
 */
public class MlInferenceClient {

    private static final Logger log = LoggerFactory.getLogger(MlInferenceClient.class);

    private final WebClient client;
    private final ObjectMapper mapper;
    private final String serviceToken;
    private final long timeoutMs;

    public MlInferenceClient(WebClient.Builder builder, IrrigationProperties properties,
                             ObjectMapper mapper) {
        this.client = builder.baseUrl(properties.getPredictionBaseUrl()).build();
        this.mapper = mapper;
        this.serviceToken = properties.getServiceToken();
        this.timeoutMs = timeout(properties.getMlTimeoutMs());
    }

    /**
     * Interroge le worker sur un horizon donne.
     *
     * @param parcelId  parcelle ciblee, pour la tracabilite
     * @param horizon   horizon en jours
     * @param features  variables du modele hybride
     * @param probeAge  age du dernier releve de sonde
     * @return prediction complete, ou vide si le worker est indisponible
     */
    public Optional<MlPrediction> predict(String parcelId, int horizon,
                                          Map<String, Double> features, long probeAge) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("parcelId", parcelId);
        body.put("horizonDays", horizon);
        body.put("features", features);
        body.put("probeAgeDays", probeAge);

        try {
            String json = client.post()
                    .uri("/v1/predict")
                    .headers(headers -> {
                        if (serviceToken != null && !serviceToken.isBlank()) {
                            headers.set("x-service-token", serviceToken);
                        }
                    })
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofMillis(timeoutMs))
                    .onErrorResume(e -> {
                        log.warn("Worker ML injoignable : {}", e.toString());
                        return Mono.empty();
                    })
                    .block();
            return Optional.ofNullable(json).map(this::parse);
        } catch (RuntimeException ex) {
            log.warn("Appel au worker ML en echec : {}", ex.toString());
            return Optional.empty();
        }
    }

    private MlPrediction parse(String json) {
        try {
            JsonNode node = mapper.readTree(json);
            JsonNode uncertainty = node.path("uncertainty");
            return new MlPrediction(
                    node.path("doseMm").asDouble(0.0),
                    node.path("doseM3PerHa").asDouble(0.0),
                    node.path("rawModelDoseMm").asDouble(node.path("doseMm").asDouble(0.0)),
                    node.path("status").asText("OK"),
                    readFlags(node.path("ruleFlags")),
                    new MlPrediction.Uncertainty(
                            uncertainty.path("level").asText(null),
                            uncertainty.path("method").asText(null),
                            uncertainty.path("lowMm").asDouble(0.0),
                            uncertainty.path("highMm").asDouble(0.0),
                            uncertainty.path("safetyDoseMm").asDouble(0.0)),
                    node.path("modelName").asText("hybride_fao56_boosting"),
                    node.path("modelVersion").asText("unknown"),
                    node.path("probeAgeDays").asLong(0L),
                    node.path("horizonDays").asInt(0),
                    Math.round(node.path("latencyMs").asDouble(0.0)));
        } catch (Exception ex) {
            throw new IllegalStateException("Reponse du worker ML illisible", ex);
        }
    }

    private static List<String> readFlags(JsonNode node) {
        if (!node.isArray()) {
            return List.of();
        }
        List<String> flags = new ArrayList<>();
        node.forEach(n -> flags.add(n.asText()));
        return List.copyOf(flags);
    }

    /** Sante du worker, pour la supervision. */
    @SuppressWarnings("unchecked")
    public Optional<Map<String, Object>> health() {
        try {
            String json = client.get().uri("/health")
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofMillis(timeoutMs))
                    .onErrorResume(e -> Mono.empty())
                    .block();
            if (json == null || json.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(mapper.readValue(json, Map.class));
        } catch (Exception ex) {
            log.debug("Sante du worker ML indisponible : {}", ex.toString());
            return Optional.empty();
        }
    }

    /** Variables attendues par le modele servi. */
    public Optional<List<String>> featureList() {
        try {
            String json = client.get().uri("/v1/model")
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofMillis(timeoutMs))
                    .onErrorResume(e -> Mono.empty())
                    .block();
            if (json == null) {
                return Optional.empty();
            }
            JsonNode node = mapper.readTree(json).path("featureListHybrid");
            List<String> features = new ArrayList<>();
            node.forEach(n -> features.add(n.asText()));
            return Optional.of(List.copyOf(features));
        } catch (Exception ex) {
            log.debug("Liste des variables indisponible : {}", ex.toString());
            return Optional.empty();
        }
    }

    private static long timeout(long configured) {
        return configured <= 0 ? 2500L : configured;
    }
}