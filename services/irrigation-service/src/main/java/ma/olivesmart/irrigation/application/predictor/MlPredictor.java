package ma.olivesmart.irrigation.application.predictor;

import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.databind.ObjectMapper;

import ma.olivesmart.irrigation.config.IrrigationProperties;
import ma.olivesmart.irrigation.domain.DailyWeather;
import ma.olivesmart.irrigation.domain.ParcelSignals;
import ma.olivesmart.irrigation.infrastructure.ml.MlFeatureProjector;
import ma.olivesmart.irrigation.infrastructure.ml.MlInferenceClient;
import ma.olivesmart.irrigation.infrastructure.ml.MlPrediction;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Predicteur adosse au worker Python OLV-3.
 *
 * <p>Il projette les signaux de la parcelle sur les 32 variables du modele
 * hybride, interroge {@code ml-inference-service} puis renvoie la <em>sortie
 * brute</em> du modele. Les garde-fous metier (plafond de debit, pluie prevue,
 * quota, dose negligeable) sont appliques une seule fois, dans le worker : la
 * dose finale et l'intervalle conforme sont lus depuis sa reponse et non
 * recalcules ici, pour eviter une double application.</p>
 *
 * <p>Quand le worker est injoignable, {@link #supports(int)} renvoie faux et le
 * service applicatif bascule sur le bilan FAO-56 en marquant la recommandation
 * comme degradee (source {@code FAO_FALLBACK}).</p>
 */
public class MlPredictor implements Predictor {

    private static final Logger log = LoggerFactory.getLogger(MlPredictor.class);

    private final MlInferenceClient client;
    private final IrrigationProperties properties;

    /** Derniere prediction obtenue, lue par {@link ma.olivesmart.irrigation.application.IrrigationService}. */
    private volatile MlPrediction lastPrediction;

    public MlPredictor(WebClient.Builder builder, IrrigationProperties properties,
                       ObjectMapper mapper) {
        this.client = new MlInferenceClient(builder, properties, mapper);
        this.properties = properties;
    }

    @Override
    public String code() {
        return "olv3-hybride-fao56";
    }

    @Override
    public String version() {
        MlPrediction prediction = lastPrediction;
        return prediction == null ? properties.getModelVersion() : prediction.modelVersion();
    }

    @Override
    public boolean supports(int horizonDays) {
        return horizonDays > 0 && client.health().isPresent();
    }

    @Override
    public double predictNetDoseMm(ParcelSignals signals) {
        lastPrediction = null;
        double etcSumMm = estimatedEtcSumMm(signals);
        var features = MlFeatureProjector.project(signals, etcSumMm,
                properties.getProfileTawMm(), properties.getProfileKc());

        Optional<MlPrediction> response = client.predict(
                signals.parcelId().toString(), signals.horizonDays(), features,
                MlFeatureProjector.probeAgeDays(signals));

        if (response.isEmpty()) {
            log.warn("Worker ML indisponible pour la parcelle {}", signals.parcelId());
            return Double.NaN;
        }
        MlPrediction prediction = response.get();
        lastPrediction = prediction;
        return prediction.rawModelDoseMm();
    }

    /**
     * Derniere prediction detaillee du worker.
     *
     * @return prediction complete, ou vide si le worker n'a pas repondu
     */
    public Optional<MlPrediction> lastPrediction() {
        return Optional.ofNullable(lastPrediction);
    }

    /** Vrai si le worker repond a {@code /health}. */
    public boolean isReachable() {
        return client.health().isPresent();
    }

    /** Sante brute du worker, pour la supervision. */
    public Optional<java.util.Map<String, Object>> health() {
        return client.health();
    }

    /** Flags metier renvoyes par le worker pour la derniere prediction. */
    public List<String> lastRuleFlags() {
        MlPrediction prediction = lastPrediction;
        return prediction == null ? List.of() : prediction.ruleFlags();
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
}