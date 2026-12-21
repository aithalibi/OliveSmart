package ma.olivesmart.prediction.application;

import com.fasterxml.jackson.databind.ObjectMapper;

import ma.olivesmart.prediction.config.MlInferenceProperties;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

/**
 * Le worker ML est un composant externe : son indisponibilite ne doit jamais
 * empecher de produire une dose. Ces tests fixent ce repli et la projection des
 * variables attendues par le modele OLV-3.
 */
class MlDoseModelTest {

    private static final DoseModel.FeatureVector VECTOR = new DoseModel.FeatureVector(
            7, 52.0, 36.0, 0.0, 42.0, 0L, 30.0, 110.0, 55.0, 0.7);

    private final Fao56DoseModel fallback = new Fao56DoseModel();

    @Test
    void retombeSurFao56QuandLeWorkerEstInjoignable() {
        MlDoseModel model = new MlDoseModel(unreachableClient(), fallback, true);

        double dose = model.predict(VECTOR);

        assertThat(dose).isEqualTo(fallback.predict(VECTOR)).isPositive();
    }

    @Test
    void retombeSurFao56QuandLeWorkerEstDesactive() {
        MlDoseModel model = new MlDoseModel(unreachableClient(), fallback, false);

        assertThat(model.predict(VECTOR)).isEqualTo(fallback.predict(VECTOR));
        assertThat(model.predictDetailed("parcel", VECTOR)).isEmpty();
    }

    @Test
    void construitLesVariablesAttenduesParLeModele() {
        MlDoseModel model = new MlDoseModel(unreachableClient(), fallback, true);

        var features = model.features(VECTOR);

        assertThat(features).hasSize(32)
                .containsKeys("fao_H", "fao_probe_H", "probe_dr", "fc_et0_sum", "sm07_lag5");
        assertThat(features.get("fao_H")).isEqualTo(36.0);
        assertThat(features.get("probe_age")).isEqualTo(0.0);
        double expectedProbeH = (VECTOR.tawMm() * (1 - VECTOR.sensorHumidityPct() / 100.0)
                + VECTOR.etcSumMm()) / 0.9;
        assertThat(features.get("fao_probe_H")).isCloseTo(expectedProbeH, offset(1e-6));
    }

    @Test
    void marqueLaSondeAbsenteParUneValeurNonFinie() {
        DoseModel.FeatureVector sansSonde = new DoseModel.FeatureVector(
                7, 52.0, 36.0, 0.0, null, null, null, 110.0, 55.0, 0.7);

        var features = new MlDoseModel(unreachableClient(), fallback, true).features(sansSonde);

        assertThat(features.get("fao_probe_H")).isNaN();
        assertThat(features.get("probe_age")).isEqualTo(99.0);
    }

    @Test
    void annonceLaFamilleHybridePourEtreSelectionneParLeService() {
        assertThat(new MlDoseModel(unreachableClient(), fallback, true).famille())
                .isEqualTo(MlDoseModel.FAMILLE)
                .isEqualToIgnoringCase("HYBRIDE");
    }

    @Test
    void reconstitueLaMeteoQuandElleEstAbsente() {
        var features = new MlDoseModel(unreachableClient(), fallback, true).features(VECTOR);

        assertThat(features).hasSize(32);
        // Sans meteo, tmean/tmax/tmin suivent la saisonnalite figee (doy = 180) :
        // le modele conserve des valeurs deterministes et plausibles, pas des zeros.
        assertThat(features.get("tmean")).isBetween(20.0, 24.0);
        assertThat(features.get("tmax")).isBetween(28.0, 32.0);
        assertThat(features.get("tmin")).isBetween(12.0, 16.0);
        assertThat(features.get("rh")).isEqualTo(55.0);
        assertThat(features.get("u2")).isEqualTo(2.5);
        assertThat(features.get("p_s7")).isZero();
    }

    @Test
    void utiliseLaMeteoFournieAuLieuDeLaReconstitutionSaisonniere() {
        DoseModel.Weather meteo = new DoseModel.Weather(
                18.0, 26.0, 11.0, 72.0, 3.4, 19.5, 12.0, 25.0, 48.0, 4.0);
        DoseModel.FeatureVector avecMeteo = new DoseModel.FeatureVector(
                7, 52.0, 36.0, 0.0, 42.0, 0L, 30.0, 110.0, 55.0, 0.7, meteo);

        var features = new MlDoseModel(unreachableClient(), fallback, true).features(avecMeteo);

        assertThat(features).hasSize(32);
        assertThat(features.get("tmean")).isEqualTo(18.0);
        assertThat(features.get("tmax")).isEqualTo(26.0);
        assertThat(features.get("tmin")).isEqualTo(11.0);
        assertThat(features.get("rh")).isEqualTo(72.0);
        assertThat(features.get("u2")).isEqualTo(3.4);
        assertThat(features.get("rs")).isEqualTo(19.5);
        assertThat(features.get("p_s7")).isEqualTo(12.0);
        assertThat(features.get("p_s14")).isEqualTo(25.0);
        assertThat(features.get("p_s30")).isEqualTo(48.0);
        assertThat(features.get("dry_days")).isEqualTo(4.0);
        assertThat(features.get("tmax_m7")).isEqualTo(26.0);
    }

    @Test
    void exposeDesReglagesParDefautUtilisables() {
        MlInferenceProperties properties = new MlInferenceProperties();

        assertThat(properties.isEnabled()).isTrue();
        assertThat(properties.getBaseUrl()).isEqualTo("http://localhost:8097");
        assertThat(properties.getTimeout()).isEqualTo(Duration.ofMillis(900));
    }

    private MlInferenceClient unreachableClient() {
        return MlDoseModel.buildClient("http://127.0.0.1:1", "",
                Duration.ofMillis(150), new ObjectMapper());
    }
}
