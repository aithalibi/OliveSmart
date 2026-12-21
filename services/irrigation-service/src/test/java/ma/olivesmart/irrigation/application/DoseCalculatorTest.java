package ma.olivesmart.irrigation.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import ma.olivesmart.irrigation.application.predictor.Predictor;
import ma.olivesmart.irrigation.domain.DailyWeather;
import ma.olivesmart.irrigation.domain.ParcelSignals;
import ma.olivesmart.irrigation.infrastructure.ProbeSnapshot;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests du calcul de dose : orchestration predicteur + garde-fous et bornes de
 * l'intervalle de confiance. Aucun contexte Spring, aucune base de donnees.
 */
class DoseCalculatorTest {

    private final DoseCalculator calculator = new DoseCalculator();

    private static final LocalDate SUMMER = LocalDate.of(2024, 7, 18);

    /** Predicteur factice a dose fixe, pour isoler les garde-fous. */
    private record FixedPredictor(double doseMm) implements Predictor {
        @Override
        public String code() {
            return "fixed";
        }

        @Override
        public String version() {
            return "test";
        }

        @Override
        public boolean supports(int horizonDays) {
            return true;
        }

        @Override
        public double predictNetDoseMm(ParcelSignals signals) {
            return doseMm;
        }
    }

    private static ParcelSignals signals(int horizonDays, double et0PerDay, double rainPerDay,
                                         Double quota, List<String> degradation) {
        List<DailyWeather> days = new ArrayList<>();
        for (int i = 0; i < horizonDays; i++) {
            days.add(new DailyWeather(SUMMER.plusDays(i), et0PerDay, rainPerDay));
        }
        return new ParcelSignals(UUID.randomUUID(), horizonDays, days, null, quota,
                ProbeSnapshot.fresh(25.0, Instant.now(), UUID.randomUUID()),
                false, degradation);
    }

    @Test
    @DisplayName("Une dose sous les plafonds passe sans drapeau")
    void nominalDoseIsUnchanged() {
        var result = calculator.compute(signals(7, 0.0, 0.0, null, List.of()), new FixedPredictor(30.0));

        assertThat(result.rawDoseMm()).isEqualTo(30.0);
        assertThat(result.doseMm()).isEqualTo(30.0);
        assertThat(result.flags()).isEmpty();
    }

    @Test
    @DisplayName("Le plafond de debit borne la dose a 9 mm par jour")
    void doseIsCappedBySystemRate() {
        var result = calculator.compute(signals(7, 0.0, 0.0, null, List.of()), new FixedPredictor(500.0));

        assertThat(result.doseMm()).isEqualTo(63.0);
        assertThat(result.flags()).contains("PLAFOND_DEBIT_SYSTEME");
    }

    @Test
    @DisplayName("Une pluie prevue au-dela du seuil divise la dose par deux")
    void heavyRainHalvesTheDose() {
        // 3 jours x 6 mm = 18 mm, au-dela du seuil de 15 mm
        var result = calculator.compute(signals(3, 0.0, 6.0, null, List.of()), new FixedPredictor(20.0));

        assertThat(result.doseMm()).isEqualTo(10.0);
        assertThat(result.flags()).contains("PLUIE_PREVUE_DOSE_REDUITE");
    }

    @Test
    @DisplayName("Un quota d'eau insuffisant borne la dose en m3/ha")
    void quotaLimitsTheDose() {
        // quota 50 m3/ha equivaut a 5 mm
        var result = calculator.compute(signals(7, 0.0, 0.0, 50.0, List.of()), new FixedPredictor(40.0));

        assertThat(result.doseMm()).isEqualTo(5.0);
        assertThat(result.flags()).contains("QUOTA_EAU_ATTEINT");
    }

    @Test
    @DisplayName("Une dose infime est ramenee a zero")
    void negligibleDoseIsZeroed() {
        var result = calculator.compute(signals(3, 0.0, 0.0, null, List.of()), new FixedPredictor(1.5));

        assertThat(result.doseMm()).isZero();
        assertThat(result.flags()).contains("DOSE_NEGLIGEABLE");
    }

    @Test
    @DisplayName("Les donnees degradees elargissent l'intervalle de confiance")
    void degradedSignalsWidenTheInterval() {
        var nominal = calculator.compute(signals(7, 0.0, 0.0, null, List.of()), new FixedPredictor(40.0));
        var degraded = calculator.compute(
                signals(7, 0.0, 0.0, null, List.of("SENSOR_STALE")), new FixedPredictor(40.0));

        double nominalWidth = nominal.intervalHigh() - nominal.doseMm();
        double degradedWidth = degraded.intervalHigh() - degraded.doseMm();

        assertThat(degradedWidth).isGreaterThan(nominalWidth);
        assertThat(degraded.intervalLow()).isLessThanOrEqualTo(degraded.doseMm());
        assertThat(degraded.intervalHigh()).isGreaterThanOrEqualTo(degraded.doseMm());
    }

    @Test
    @DisplayName("L'intervalle reste dans les bornes physiques du systeme")
    void intervalStaysWithinPhysicalBounds() {
        var result = calculator.compute(signals(3, 0.0, 0.0, null, List.of()), new FixedPredictor(27.0));

        assertThat(result.doseMm()).isEqualTo(27.0);
        assertThat(result.intervalHigh()).isLessThanOrEqualTo(27.0);
        assertThat(result.intervalLow()).isGreaterThanOrEqualTo(0.0);
    }

    @Test
    @DisplayName("Les bornes de l'intervalle sont arrondies au dixieme")
    void intervalIsRoundedToOneDecimal() {
        var result = calculator.compute(signals(14, 0.0, 0.0, null, List.of()), new FixedPredictor(11.1));

        assertThat(result.intervalLow() * 10).isEqualTo(Math.rint(result.intervalLow() * 10));
        assertThat(result.intervalHigh() * 10).isEqualTo(Math.rint(result.intervalHigh() * 10));
    }
}
