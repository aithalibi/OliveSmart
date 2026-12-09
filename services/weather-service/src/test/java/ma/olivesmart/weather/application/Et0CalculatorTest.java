package ma.olivesmart.weather.application;

import ma.olivesmart.common.domain.agro.PenmanMonteith;
import ma.olivesmart.weather.domain.DailyWeather;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Verifie que le calculateur delegue fidelement a FAO-56 (PenmanMonteith) sans
 * reimplementer aucune formule. Valeurs de reference issues du notebook OLV-3.
 */
class Et0CalculatorTest {

    private static final double LAT = 31.63;
    private static final double ELEV = 460.0;
    private static final double TOL = 1e-4;

    private final Et0Calculator calculator = new Et0Calculator();

    /** Le 19 juillet 2024 correspond au jour de l'annee 201 (proche de la reference 200). */
    private static DailyWeather referenceDay() {
        return new DailyWeather(LocalDate.of(2024, 7, 18), 28.0, 38.0, 19.0, 45.0, 3.0, 28.0, 0.0);
    }

    @Test
    @DisplayName("ET0 de reference (lat 31.63, elev 460, doy 200) vaut 8.533441 mm")
    void et0MatchesReferenceValue() {
        LocalDate day200 = LocalDate.of(2024, 1, 1).plusDays(199);
        assertThat(day200.getDayOfYear()).isEqualTo(200);

        DailyWeather weather = new DailyWeather(day200, 28.0, 38.0, 19.0, 45.0, 3.0, 28.0, 0.0);
        Et0Result result = calculator.compute(weather, LAT, ELEV);

        double expected = PenmanMonteith.et0(28, 38, 19, 45, 3.0, 28.0, 200, LAT, ELEV);
        assertThat(result.et0Mm()).isCloseTo(8.533441, within(TOL));
        assertThat(result.et0Mm()).isCloseTo(expected, within(1e-12));
        assertThat(result.day()).isEqualTo(day200);
    }

    @Test
    @DisplayName("le coefficient cultural vaut 0.70 en pleine saison (jour 200)")
    void kcInSeason() {
        LocalDate day200 = LocalDate.of(2024, 1, 1).plusDays(199);
        DailyWeather weather = new DailyWeather(day200, 28.0, 38.0, 19.0, 45.0, 3.0, 28.0, 0.0);

        assertThat(calculator.compute(weather, LAT, ELEV).kc()).isEqualTo(0.70);
    }

    @Test
    @DisplayName("le coefficient cultural vaut 0.65 hors saison (jour 50)")
    void kcOffSeason() {
        LocalDate day50 = LocalDate.of(2024, 1, 1).plusDays(49);
        assertThat(day50.getDayOfYear()).isEqualTo(50);
        DailyWeather weather = new DailyWeather(day50, 14.0, 22.0, 7.0, 60.0, 2.0, 12.0, 0.0);

        assertThat(calculator.compute(weather, LAT, ELEV).kc()).isEqualTo(0.65);
    }

    @Test
    @DisplayName("ETc est le produit ET0 x Kc et la pluie efficace suit FAO-56")
    void etcAndEffectiveRainfall() {
        DailyWeather weather = new DailyWeather(LocalDate.of(2024, 7, 18), 28.0, 38.0, 19.0, 45.0, 3.0, 28.0, 25.0);
        Et0Result result = calculator.compute(weather, LAT, ELEV);

        assertThat(result.etcMm()).isCloseTo(result.kc() * result.et0Mm(), within(1e-12));
        assertThat(result.etcMm()).isCloseTo(PenmanMonteith.etc(result.kc(), result.et0Mm()), within(1e-12));
        assertThat(result.effectiveRainMm())
                .isCloseTo(PenmanMonteith.effectiveRainfall(25.0), within(1e-12));
    }

    @Test
    @DisplayName("la pluie efficace reste identique sous 10 mm")
    void effectiveRainfallUnderTen() {
        DailyWeather weather = new DailyWeather(referenceDay().day(), 20.0, 26.0, 12.0, 70.0, 1.5, 15.0, 4.0);
        Et0Result result = calculator.compute(weather, LAT, ELEV);

        assertThat(result.effectiveRainMm()).isCloseTo(4.0, within(1e-12));
    }
}
