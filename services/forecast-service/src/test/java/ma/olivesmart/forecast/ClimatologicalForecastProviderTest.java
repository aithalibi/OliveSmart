package ma.olivesmart.forecast;

import ma.olivesmart.forecast.application.ClimatologicalForecastProvider;
import ma.olivesmart.forecast.domain.DailyForecastPoint;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ClimatologicalForecastProviderTest {

    private final ClimatologicalForecastProvider provider = new ClimatologicalForecastProvider();

    private static final UUID PARCEL = UUID.fromString("3f1c9a4e-1d2b-4c3d-8e5f-0a1b2c3d4e5f");
    private static final LocalDate FROM = LocalDate.of(2026, 7, 15);

    @Test
    void producesDeterministicValuesForSameParcelAndDay() {
        List<DailyForecastPoint> first = provider.forecast(PARCEL, FROM, 7);
        List<DailyForecastPoint> second = provider.forecast(PARCEL, FROM, 7);

        assertThat(second).isEqualTo(first);

        DailyForecastPoint point = first.get(3);
        DailyForecastPoint again = provider.forecast(PARCEL, point.day(), 1).get(0);
        assertThat(again).isEqualTo(point);
    }

    @Test
    void returnsExactlyRequestedNumberOfDaysStartingAtFrom() {
        List<DailyForecastPoint> points = provider.forecast(PARCEL, FROM, 14);

        assertThat(points).hasSize(14);
        assertThat(points.get(0).day()).isEqualTo(FROM);
        for (int i = 0; i < points.size(); i++) {
            assertThat(points.get(i).day()).isEqualTo(FROM.plusDays(i));
        }
    }

    @Test
    void rainAndEt0AreNeverNegative() {
        List<DailyForecastPoint> points = provider.forecast(PARCEL, FROM, 14);

        assertThat(points).allSatisfy(point -> {
            assertThat(point.rainMm()).isGreaterThanOrEqualTo(0.0);
            assertThat(point.et0Mm()).isGreaterThanOrEqualTo(0.0);
        });
    }
}
