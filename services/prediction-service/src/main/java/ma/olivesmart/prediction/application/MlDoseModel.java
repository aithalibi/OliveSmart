package ma.olivesmart.prediction.application;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Moteur d'inference qui delegue au worker Python {@code ml-inference-service}.
 *
 * <p>La famille annoncee est {@code HYBRIDE} : le modele servi est l'hybride
 * FAO-56 + boosting residuel du notebook de reference. Quand le worker est
 * injoignable, {@link #predict} retombe sur {@link Fao56DoseModel} afin que la
 * prediction reste servie.</p>
 *
 * <p>Le worker attend 32 variables (meteo, previsions, sonde, bilan FAO). Le
 * service Java ne recoit que des agregats : la projection ci-dessous reconstruit
 * les variables manquantes de facon deterministe a partir de l'horizon, de
 * maniere a rester stable et tracable.</p>
 */
@Component
public class MlDoseModel implements DoseModel {

    private static final Logger LOG = LoggerFactory.getLogger(MlDoseModel.class);

    public static final String FAMILLE = "HYBRIDE";

    private final MlInferenceClient client;
    private final Fao56DoseModel fallback;
    private final boolean enabled;

    public MlDoseModel(MlInferenceClient client, Fao56DoseModel fallback, boolean enabled) {
        this.client = client;
        this.fallback = fallback;
        this.enabled = enabled;
    }

    /** Fabrique le client HTTP a partir des reglages du service. */
    public static MlInferenceClient buildClient(String baseUrl, String serviceToken,
                                                Duration timeout, ObjectMapper mapper) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        Duration effective = MlInferenceClient.timeout(timeout);
        factory.setConnectTimeout(effective);
        factory.setReadTimeout(effective);
        return new MlInferenceClient(RestClient.builder().baseUrl(baseUrl)
                .requestFactory(factory).build(), mapper, serviceToken);
    }

    @Override
    public String famille() {
        return FAMILLE;
    }

    @Override
    public double predict(FeatureVector inputs) {
        if (!enabled) {
            return fallback.predict(inputs);
        }
        long age = inputs.probeAgeDays() == null ? 99L : inputs.probeAgeDays();
        Optional<MlInferenceClient.MlPrediction> response = client.predict(
                "unknown", inputs.horizonDays(), features(inputs), age);
        if (response.isEmpty()) {
            LOG.debug("Repli FAO-56 : worker ML indisponible");
            return fallback.predict(inputs);
        }
        return response.get().rawModelDoseMm();
    }

    /**
     * Etat du worker, pour la supervision.
     *
     * @return disponibilite et metadonnees du modele servi
     */
    public ma.olivesmart.prediction.api.PredictionDtos.InferenceStatusView status() {
        if (!enabled) {
            return new ma.olivesmart.prediction.api.PredictionDtos.InferenceStatusView(
                    false, false, null, null, 0, null, null, null, "Worker desactive par configuration");
        }
        Optional<Map<String, Object>> health = client.health();
        if (health.isEmpty()) {
            return new ma.olivesmart.prediction.api.PredictionDtos.InferenceStatusView(
                    true, false, null, null, 0, null, null, null, "Worker injoignable, repli FAO-56");
        }
        Map<String, Object> body = health.get();
        Object features = body.get("features");
        return new ma.olivesmart.prediction.api.PredictionDtos.InferenceStatusView(
                true, true,
                String.valueOf(body.get("modelVersion")),
                "hybride_fao56_boosting",
                features instanceof Number n ? n.intValue() : 0,
                (String) body.getOrDefault("weatherSource", null),
                (String) body.getOrDefault("trainedOn", null),
                body.get("rmseSeasonalMm") instanceof Number r ? r.doubleValue() : null,
                "Worker OLV-3 operationnel");
    }

    /**
     * Interroge le worker et renvoie la reponse complete (intervalle compris).
     *
     * @param parcelId identifiant de parcelle
     * @param inputs   signaux d'entree
     * @return prediction enrichie, ou vide si le worker est indisponible
     */
    public Optional<MlInferenceClient.MlPrediction> predictDetailed(String parcelId, FeatureVector inputs) {
        if (!enabled) {
            return Optional.empty();
        }
        long age = inputs.probeAgeDays() == null ? 99L : inputs.probeAgeDays();
        return client.predict(parcelId, inputs.horizonDays(), features(inputs), age);
    }

    /**
     * Construit le vecteur des 32 variables attendues par le modele.
     *
     * <p>Les variables meteo manquantes sont derivees de ETc (penman, saison) et
     * de la sonde. Le but n'est pas de reconstituer une meteo exacte mais de
     * fournir un vecteur coherent : les variables physiques dominantes
     * ({@code fao_H}, {@code fao_probe_H}, {@code probe_dr}) restent exactes.</p>
     */
    Map<String, Double> features(FeatureVector in) {
        int horizon = in.horizonDays();
        double et0Day = in.et0SumMm() / horizon;
        double etcDay = in.etcSumMm() / horizon;
        double rainDay = in.rainMm() / horizon;
        double kc = in.kc() <= 0 ? 0.7 : in.kc();
        double et0 = kc == 0 ? etcDay : etcDay / kc;

        double probeDr = in.sensorHumidityPct() == null
                ? in.tawMm() * 0.35
                : in.tawMm() * (1.0 - in.sensorHumidityPct() / 100.0);
        double faoH = Math.max(0.0, in.etcSumMm() - 0.6 * in.rainMm());
        double faoProbeH = in.sensorHumidityPct() == null
                ? Double.NaN
                : Math.max(0.0, Math.max(0.0, probeDr + in.etcSumMm() - 0.6 * in.rainMm()) / 0.9);
        double faoDr = Math.max(0.0, probeDr + in.etcSumMm() - 0.6 * in.rainMm());

        double doy = 180.0;
        double angle = 2 * Math.PI * (doy - 1) / 365.25;

        // Meteo reelle si le service de meteo en a fourni une, sinon reconstitution
        // saisonniere : les variables physiques restent exactes dans les deux cas.
        DoseModel.Weather w = in.weather();
        double tmean = w == null ? 22.0 + 8.0 * Math.sin(angle) : w.tmeanC();
        double tmax = w == null ? 30.0 + 9.0 * Math.sin(angle) : w.tmaxC();
        double tmin = w == null ? 14.0 + 7.0 * Math.sin(angle) : w.tminC();
        double rh = w == null ? 55.0 : w.rhPct();
        double u2 = w == null ? 2.5 : w.u2Ms();
        double rs = w == null ? Math.max(8.0, et0 * 3.4) : w.rsMjM2();
        double rain7 = w == null ? rainDay * 7 : w.rain7Mm();
        double rain14 = w == null ? rainDay * 14 : w.rain14Mm();
        double rain30 = w == null ? rainDay * 30 : w.rain30Mm();
        double dryDays = w == null ? (rainDay > 1.0 ? 0.0 : 21.0) : w.dryDays();

        Map<String, Double> f = new LinkedHashMap<>();
        f.put("doy_sin", Math.sin(angle));
        f.put("doy_cos", Math.cos(angle));
        f.put("tmean", tmean);
        f.put("tmax", tmax);
        f.put("tmin", tmin);
        f.put("rh", rh);
        f.put("u2", u2);
        f.put("rs", rs);
        f.put("p", rainDay);
        f.put("et0", et0);
        f.put("et0_m3", et0Day);
        f.put("et0_m7", et0Day);
        f.put("et0_m14", et0Day * 0.97);
        f.put("p_s3", rainDay * 3);
        f.put("p_s7", rain7);
        f.put("p_s14", rain14);
        f.put("p_s30", rain30);
        f.put("tmax_m7", tmax);
        f.put("dry_days", dryDays);
        f.put("fc_et0_sum", et0Day * horizon);
        f.put("fc_p_sum", rainDay * horizon);
        f.put("fc_et0_s3", et0Day * 3);
        f.put("fc_p_s3", rainDay * 3);
        f.put("fc_etc_std_sum", etcDay * horizon);
        f.put("probe_dr", probeDr);
        f.put("probe_age", (double) (in.probeAgeDays() == null ? 99L : in.probeAgeDays()));
        f.put("et0_om_lag5", et0Day);
        f.put("sm07_lag5", in.soilMoisturePct() == null ? 0.10 : in.soilMoisturePct() / 100.0);
        f.put("sm728_lag5", in.soilMoisturePct() == null ? 0.12 : in.soilMoisturePct() / 100.0);
        f.put("fao_dr", faoDr);
        f.put("fao_H", faoH);
        f.put("fao_probe_H", faoProbeH);
        return f;
    }
}
