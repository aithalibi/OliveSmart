package ma.olivesmart.recommendation.infrastructure;

import java.time.LocalDate;
import java.util.List;

import ma.olivesmart.recommendation.domain.DailyWeather;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Tests du repli climatologique utilise quand forecast-service est indisponible. */
class ClimatologicalWeatherFallbackTest {

    @Test
    @DisplayName("Le repli renvoie exactement le nombre de jours demande")
    void returnsRequestedHorizon() {
        List<DailyWeather> days = ClimatologicalWeatherFallback.generate(LocalDate.of(2024, 7, 20), 7);

        assertThat(days).hasSize(7);
        assertThat(days.get(0).day()).isEqualTo(LocalDate.of(2024, 7, 20));
        assertThat(days.get(6).day()).isEqualTo(LocalDate.of(2024, 7, 26));
    }

    @Test
    @DisplayName("Le repli est deterministe")
    void isDeterministic() {
        LocalDate start = LocalDate.of(2024, 4, 10);
        List<DailyWeather> first = ClimatologicalWeatherFallback.generate(start, 14);
        List<DailyWeather> second = ClimatologicalWeatherFallback.generate(start, 14);

        assertThat(first).isEqualTo(second);
    }

    @Test
    @DisplayName("Les ET0 et pluies restent physiquement plausibles")
    void valuesArePlausible() {
        List<DailyWeather> days = ClimatologicalWeatherFallback.generate(LocalDate.of(2024, 7, 20), 14);

        assertThat(days).allSatisfy(d -> {
            assertThat(d.et0Mm()).isBetween(0.0, 15.0);
            assertThat(d.rainMm()).isGreaterThanOrEqualTo(0.0);
        });
    }

    @Test
    @DisplayName("L'ete est plus evapotranspirant que l'hiver")
    void summerEt0ExceedsWinterEt0() {
        double summer = ClimatologicalWeatherFallback.generate(LocalDate.of(2024, 7, 15), 3).stream()
                .mapToDouble(DailyWeather::et0Mm).average().orElse(0.0);
        double winter = ClimatologicalWeatherFallback.generate(LocalDate.of(2024, 1, 15), 3).stream()
                .mapToDouble(DailyWeather::et0Mm).average().orElse(0.0);

        assertThat(summer).isGreaterThan(winter);
    }
}
