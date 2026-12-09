package ma.olivesmart.recommendation.application;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import ma.olivesmart.common.domain.irrigation.DegradedReason;
import ma.olivesmart.recommendation.domain.DailyWeather;
import ma.olivesmart.recommendation.domain.ParcelSignals;
import ma.olivesmart.recommendation.infrastructure.ParcelSnapshot;
import ma.olivesmart.recommendation.infrastructure.ProbeSnapshot;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests de la collecte des signaux : aucune panne amont ne doit faire echouer la
 * requete, chaque source manquante doit etre tracee comme degradation.
 */
class SignalCollectorTest {

    private static final UUID PARCEL = UUID.randomUUID();

    private static DailyWeather day(LocalDate d) {
        return new DailyWeather(d, 6.0, 0.0);
    }

    private static SignalCollector collectorWith(List<DailyWeather> weather, ProbeSnapshot probe,
                                                 ParcelSnapshot parcel) {
        WeatherPortStub weatherPort = new WeatherPortStub(weather);
        return new SignalCollector(weatherPort,
                id -> probe,
                id -> parcel);
    }

    @Test
    @DisplayName("Une meteo complete et une sonde fraiche donnent des signaux nominaux")
    void nominalSignals() {
        LocalDate start = LocalDate.of(2024, 7, 18);
        var collector = collectorWith(
                List.of(day(start), day(start.plusDays(1)), day(start.plusDays(2))),
                ProbeSnapshot.fresh(28.0),
                ParcelSnapshot.of(1.5, 4000.0));

        ParcelSignals signals = collector.collect(PARCEL, 3, InstantSupport.of(LocalDate.of(2024, 7, 18)));

        assertThat(signals.isDegraded()).isFalse();
        assertThat(signals.degradation()).isEmpty();
        assertThat(signals.sensorHumidity()).isEqualTo(28.0);
        assertThat(signals.waterQuotaM3Ha()).isEqualTo(4000.0);
        assertThat(signals.et0SumMm()).isEqualTo(18.0);
    }

    @Test
    @DisplayName("Une sonde perimee degrade la recommandation")
    void staleProbeDegrades() {
        LocalDate start = LocalDate.of(2024, 7, 18);
        var collector = collectorWith(
                List.of(day(start), day(start.plusDays(1)), day(start.plusDays(2))),
                ProbeSnapshot.unavailable(),
                ParcelSnapshot.of(1.5, 4000.0));

        ParcelSignals signals = collector.collect(PARCEL, 3, InstantSupport.of(start));

        assertThat(signals.isDegraded()).isTrue();
        assertThat(signals.degradation()).containsExactly(DegradedReason.SENSOR_STALE.name());
        assertThat(signals.sensorStale()).isTrue();
    }

    @Test
    @DisplayName("Une meteo incomplete degrade sans interrompre le calcul")
    void incompleteWeatherDegrades() {
        LocalDate start = LocalDate.of(2024, 7, 18);
        var collector = collectorWith(
                List.of(day(start)),
                ProbeSnapshot.fresh(30.0),
                ParcelSnapshot.of(1.5, 4000.0));

        ParcelSignals signals = collector.collect(PARCEL, 7, InstantSupport.of(start));

        assertThat(signals.degradation()).contains(DegradedReason.WEATHER_STALE.name());
        assertThat(signals.weatherStale()).isTrue();
        assertThat(signals.weather()).hasSize(1);
    }

    @Test
    @DisplayName("Une panne totale des sources produit un signal degrade mais non nul")
    void totalOutageStillProducesSignals() {
        var collector = new SignalCollector(
                (id, from, days) -> {
                    throw new IllegalStateException("panne");
                },
                id -> {
                    throw new IllegalStateException("panne");
                },
                id -> {
                    throw new IllegalStateException("panne");
                });

        ParcelSignals signals = collector.collect(PARCEL, 3, InstantSupport.of(LocalDate.of(2024, 7, 18)));

        assertThat(signals.isDegraded()).isTrue();
        assertThat(signals.weather()).isEmpty();
        assertThat(signals.sensorHumidity()).isNull();
        assertThat(signals.waterQuotaM3Ha()).isNull();
    }

    /** Adaptateur meteo factice, pour ne pas dependre du reseau. */
    private record WeatherPortStub(List<DailyWeather> days)
            implements ma.olivesmart.recommendation.infrastructure.WeatherPort {
        @Override
        public List<DailyWeather> fetch(UUID parcelId, LocalDate from, int horizonDays) {
            return days.stream().limit(horizonDays).toList();
        }
    }

    /** Fabrique un Instant deterministe a midi UTC. */
    private static final class InstantSupport {
        private InstantSupport() {
        }

        static java.time.Instant of(LocalDate date) {
            return date.atTime(12, 0).toInstant(java.time.ZoneOffset.UTC);
        }
    }
}
