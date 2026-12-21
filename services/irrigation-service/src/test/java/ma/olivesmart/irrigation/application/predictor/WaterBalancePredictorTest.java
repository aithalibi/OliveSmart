package ma.olivesmart.irrigation.application.predictor;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import ma.olivesmart.irrigation.domain.DailyWeather;
import ma.olivesmart.irrigation.domain.ParcelSignals;
import ma.olivesmart.irrigation.infrastructure.ProbeSnapshot;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Tests du bilan hydrique FAO-56. Aucun contexte Spring, aucune base.
 */
class WaterBalancePredictorTest {

    private final WaterBalancePredictor predictor = new WaterBalancePredictor();

    private static ParcelSignals signals(LocalDate start, int days, double et0, double rain) {
        List<DailyWeather> list = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            list.add(new DailyWeather(start.plusDays(i), et0, rain));
        }
        return new ParcelSignals(UUID.randomUUID(), days, list, null, null,
                ProbeSnapshot.fresh(25.0, java.time.Instant.now(), UUID.randomUUID()),
                false, List.of());
    }

    @Test
    @DisplayName("En pleine saison, la dose vaut la somme des ETc")
    void summerDoseEqualsEtcSum() {
        // doy 200 : Kc = 0.70, aucune pluie efficace
        var signals = signals(LocalDate.of(2024, 7, 18), 7, 8.0, 0.0);
        double dose = predictor.predictNetDoseMm(signals);

        assertThat(dose).isCloseTo(7 * 0.70 * 8.0, within(1e-9));
    }

    @Test
    @DisplayName("Hors saison, le coefficient cultural retombe a 0.65")
    void winterDoseUsesLowerKc() {
        // doy 20 : Kc = 0.65
        var signals = signals(LocalDate.of(2024, 1, 20), 3, 2.0, 0.0);
        double dose = predictor.predictNetDoseMm(signals);

        assertThat(dose).isCloseTo(3 * 0.65 * 2.0, within(1e-9));
    }

    @Test
    @DisplayName("La pluie efficace reduit la dose sans jamais la rendre negative")
    void effectiveRainReducesButNeverNegates() {
        var signals = signals(LocalDate.of(2024, 7, 18), 3, 1.0, 30.0);
        double dose = predictor.predictNetDoseMm(signals);

        assertThat(dose).isGreaterThanOrEqualTo(0.0);
    }

    @Test
    @DisplayName("Une pluie faible sous le seuil n'est pas comptee comme efficace")
    void smallRainIsNotEffective() {
        // 5 mm pile n'est pas > 5 : pluie efficace nulle
        var signals = signals(LocalDate.of(2024, 7, 18), 3, 5.0, 5.0);
        double dose = predictor.predictNetDoseMm(signals);

        assertThat(dose).isCloseTo(3 * 0.70 * 5.0, within(1e-9));
    }

    @Test
    @DisplayName("Le predicteur annonce ses horizons supportes")
    void supportsOnlyConfiguredHorizons() {
        assertThat(predictor.supports(3)).isTrue();
        assertThat(predictor.supports(7)).isTrue();
        assertThat(predictor.supports(14)).isTrue();
        assertThat(predictor.supports(5)).isFalse();
        assertThat(predictor.supports(30)).isFalse();
    }

    @Test
    @DisplayName("Un horizon vide donne une dose nulle")
    void emptyHorizonYieldsZero() {
        var signals = signals(LocalDate.of(2024, 7, 18), 0, 8.0, 0.0);

        assertThat(predictor.predictNetDoseMm(signals)).isZero();
    }
}
