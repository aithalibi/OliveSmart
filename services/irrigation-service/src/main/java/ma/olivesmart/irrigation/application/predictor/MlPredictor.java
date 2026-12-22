package ma.olivesmart.irrigation.application.predictor;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import ma.olivesmart.irrigation.config.IrrigationProperties;
import ma.olivesmart.irrigation.domain.DailyWeather;
import ma.olivesmart.irrigation.domain.ParcelSignals;
import ma.olivesmart.irrigation.infrastructure.ServiceHeaders;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.reactive.function.client.WebClient;

import reactor.core.publisher.Mono;

/**
 * Predicteur adosse au service d'inference OLV-3.
 *
 * <p>Il delegue le calcul de la dose au modele entraine servi par
 * {@code prediction-service} (famille hybride, artefacts Python). Si le service
 * est injoignable ou repond en erreur, {@link #supports(int)} le declare
 * indisponible pour la requete : le service applicatif bascule alors sur le
 * bilan hydrique FAO-56 et marque la recommandation comme degradee.</p>
 */
public class MlPredictor implements Predictor {

    private static final Logger log = LoggerFactory.getLogger(MlPredictor.class);

    private final WebClient client;
    private final IrrigationProperties properties;
    private final ObjectMapper mapper = new ObjectMapper();

    private volatile boolean reachable = true;

    public MlPredictor(WebClient.Builder builder, IrrigationProperties properties) {
        this.client = builder.baseUrl(properties.getPredictionBaseUrl()).build();
        this.properties = properties;
    }

    @Override
    public String code() {
        return properties.getModelCode();
    }

    @Override
    public String version() {
        return properties.getModelVersion();
    }

    @Override
    public boolean supports(int horizonDays) {
        return horizonDays == properties.getMlHorizonDays() && reachable;
    }

    @Override
    public double predictNetDoseMm(ParcelSignals signals) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("parcelId", signals.parcelId().toString());
        body.put("horizonDays", signals.horizonDays());
        body.put("et0SumMm", round(signals.et0SumMm()));
        body.put("etcSumMm", round(estimatedEtcSumMm(signals)));
        body.put("rainMm", round(signals.rainSumMm()));
        body.put("sensorHumidityPct", signals.sensorHumidity());
        body.put("probeAgeDays", probeAgeDays(signals));
        body.put("soilMoisturePct", signals.sensorHumidity());
        body.put("tawMm", properties.getProfileTawMm());
        body.put("rawRatio", properties.getProfileRawRatio());
        body.put("kc", properties.getProfileKc());
        body.put("modelCode", properties.getModelCode());

        String payload = send(body);
        if (payload == null || payload.isBlank()) {
            reachable = false;
            return Double.NaN;
        }
        double dose = readDose(payload);
        reachable = Double.isFinite(dose);
        return dose;
    }

    /**
     * Appelle le service d'inference avec l'identite de service attendue par sa
     * chaine de securite : les services internes font confiance aux en-tetes
     * poses par la passerelle, jamais a un jeton client.
     */
    private String send(Map<String, Object> body) {
        try {
            return ServiceHeaders.withServiceIdentity(
                            client.post().uri("/api/v1/predictions").bodyValue(body), properties)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofMillis(properties.getRequestTimeoutMs()))
                    .onErrorResume(e -> {
                        log.warn("Inference OLV-3 indisponible : {}", e.toString());
                        return Mono.empty();
                    })
                    .block();
        } catch (RuntimeException e) {
            log.warn("Inference OLV-3 en echec : {}", e.toString());
            return null;
        }
    }

    private double readDose(String payload) {
        try {
            JsonNode root = mapper.readTree(payload);
            double dose = root.path("doseMm").asDouble(Double.NaN);
            if (!Double.isFinite(dose)) {
                log.warn("Reponse d'inference sans dose exploitable : {}", payload);
            }
            return dose;
        } catch (Exception e) {
            log.warn("Inference OLV-3 illisible : {}", e.toString());
            return Double.NaN;
        }
    }

    /** Le worker attend des valeurs finies : on arrondit pour eviter les NaN. */
    private static double round(double value) {
        return Double.isFinite(value) ? Math.round(value * 100.0) / 100.0 : 0.0;
    }

    /** Vrai si le dernier appel a pu joindre le service d'inference. */
    public boolean isReachable() {
        return reachable;
    }

    private static double estimatedEtcSumMm(ParcelSignals signals) {
        double etcSum = 0.0;
        for (DailyWeather day : signals.weather()) {
            double kc = ma.olivesmart.common.domain.agro.PenmanMonteith
                    .standardOliveKc(day.day().getDayOfYear());
            etcSum += day.et0Mm() * kc;
        }
        return etcSum;
    }

    private static long probeAgeDays(ParcelSignals signals) {
        if (signals.probe().measuredAt() == null) {
            return 99L;
        }
        return Math.max(0L, Duration.between(signals.probe().measuredAt(), java.time.Instant.now()).toDays());
    }
}
