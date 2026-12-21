package ma.olivesmart.prediction.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Client du worker Python {@code ml-inference-service} qui sert les artefacts
 * OLV-3 entraines (notebook de reference, cellule 87).
 *
 * <p>Toute panne (service arrete, 5xx, timeout, reponse illisible) se traduit par
 * un {@link Optional#empty()} : l'appelant retombe alors sur le moteur Java local,
 * la prediction reste donc servie en mode degrade.</p>
 */
public class MlInferenceClient {

    private static final Logger LOG = LoggerFactory.getLogger(MlInferenceClient.class);

    /** Reponse du worker : dose brute et intervalle conforme. */
    public record MlPrediction(
            double doseMm,
            double rawModelDoseMm,
            double lowMm,
            double highMm,
            double safetyDoseMm,
            String status,
            String modelName,
            String modelVersion,
            long latencyMs) {
    }

    private final RestClient client;
    private final ObjectMapper mapper;
    private final String serviceToken;

    public MlInferenceClient(RestClient client, ObjectMapper mapper, String serviceToken) {
        this.client = client;
        this.mapper = mapper;
        this.serviceToken = serviceToken;
    }

    /**
     * Interroge le worker.
     *
     * @param parcelId identifiant de parcelle, pour la tracabilite
     * @param horizon  horizon en jours
     * @param features variables du modele hybride (voir {@code /v1/model})
     * @param probeAgeDays age du dernier releve de sonde
     * @return prediction du modele entraine, ou vide si le worker est indisponible
     */
    public Optional<MlPrediction> predict(String parcelId, int horizon,
                                          Map<String, Double> features, long probeAgeDays) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("parcelId", parcelId);
        body.put("horizonDays", horizon);
        body.put("features", features);
        body.put("probeAgeDays", probeAgeDays);

        try {
            String json = client.post()
                    .uri("/v1/predict")
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> {
                        if (serviceToken != null && !serviceToken.isBlank()) {
                            headers.set("x-service-token", serviceToken);
                        }
                    })
                    .body(body)
                    .retrieve()
                    .body(String.class);
            return Optional.ofNullable(json).map(this::parse);
        } catch (RuntimeException ex) {
            LOG.warn("Worker ML indisponible, repli sur le moteur Java local : {}", ex.getMessage());
            return Optional.empty();
        }
    }

    private MlPrediction parse(String json) {
        try {
            JsonNode node = mapper.readTree(json);
            JsonNode uncertainty = node.path("uncertainty");
            return new MlPrediction(
                    node.path("rawModelDoseMm").asDouble(node.path("doseMm").asDouble()),
                    node.path("rawModelDoseMm").asDouble(),
                    uncertainty.path("lowMm").asDouble(),
                    uncertainty.path("highMm").asDouble(),
                    uncertainty.path("safetyDoseMm").asDouble(),
                    node.path("status").asText("OK"),
                    node.path("modelName").asText("hybride_fao56_boosting"),
                    node.path("modelVersion").asText("unknown"),
                    Math.round(node.path("latencyMs").asDouble()));
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException("Reponse du worker ML illisible", ex);
        }
    }

    /** Sante du worker. */
    @SuppressWarnings("unchecked")
    public Optional<Map<String, Object>> health() {
        try {
            String json = client.get().uri("/health").retrieve().body(String.class);
            if (json == null || json.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(mapper.readValue(json, Map.class));
        } catch (Exception ex) {
            LOG.debug("Worker ML injoignable : {}", ex.getMessage());
            return Optional.empty();
        }
    }

    /** Liste des variables attendues par le modele servi. */
    public Optional<List<String>> featureList() {        try {
            String json = client.get().uri("/v1/model").retrieve().body(String.class);
            if (json == null) {
                return Optional.empty();
            }
            JsonNode node = mapper.readTree(json).path("featureListHybrid");
            List<String> features = new java.util.ArrayList<>();
            node.forEach(n -> features.add(n.asText()));
            return Optional.of(List.copyOf(features));
        } catch (Exception ex) {
            LOG.debug("Feature list indisponible : {}", ex.getMessage());
            return Optional.empty();
        }
    }

    static Duration timeout(Duration configured) {
        return configured == null || configured.isNegative() || configured.isZero()
                ? Duration.ofMillis(800) : configured;
    }
}
