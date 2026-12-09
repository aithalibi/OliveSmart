package ma.olivesmart.monitoring;

import ma.olivesmart.monitoring.domain.CoverageSnapshot;
import ma.olivesmart.monitoring.domain.CoverageTracker;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CoverageTrackerTest {

    private static final Duration SENSOR_TTL = Duration.ofHours(6);
    private static final Duration WEATHER_TTL = Duration.ofHours(24);
    private static final Instant NOW = Instant.parse("2026-05-12T10:00:00Z");

    private final CoverageTracker tracker = new CoverageTracker(SENSOR_TTL, WEATHER_TTL);
    private final UUID parcelId = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Test
    @DisplayName("une parcelle jamais vue n'a pas d'instantane")
    void unknownParcelHasNoSnapshot() {
        assertThat(tracker.snapshot(parcelId, NOW)).isEmpty();
        assertThat(tracker.isKnown(parcelId)).isFalse();
        assertThat(tracker.snapshots(NOW)).isEmpty();
    }

    @Test
    @DisplayName("une lecture recente rend la donnee capteur fraiche")
    void freshSensorReadingIsFresh() {
        tracker.recordSensorReading(parcelId, NOW.minus(Duration.ofMinutes(10)));

        CoverageSnapshot snapshot = tracker.snapshot(parcelId, NOW).orElseThrow();

        assertThat(snapshot.parcelId()).isEqualTo(parcelId);
        assertThat(snapshot.sensorFresh()).isTrue();
        assertThat(snapshot.weatherFresh()).isFalse();
        assertThat(snapshot.degraded()).isTrue();
        assertThat(snapshot.reason()).isEqualTo("Donnees meteo perimees");
    }

    @Test
    @DisplayName("une lecture plus ancienne que le TTL rend la parcelle degradee")
    void staleSensorReadingDegradesParcel() {
        tracker.recordWeather(parcelId, NOW.minus(Duration.ofHours(1)));
        tracker.recordSensorReading(parcelId, NOW.minus(Duration.ofHours(7)));

        CoverageSnapshot snapshot = tracker.snapshot(parcelId, NOW).orElseThrow();

        assertThat(snapshot.sensorFresh()).isFalse();
        assertThat(snapshot.weatherFresh()).isTrue();
        assertThat(snapshot.degraded()).isTrue();
        assertThat(snapshot.reason()).isEqualTo("Mesures de capteurs perimees");
    }

    @Test
    @DisplayName("une lecture a la limite exacte du TTL reste fraiche")
    void readingAtTtlBoundaryIsFresh() {
        tracker.recordSensorReading(parcelId, NOW.minus(SENSOR_TTL));
        tracker.recordWeather(parcelId, NOW.minus(WEATHER_TTL));

        CoverageSnapshot snapshot = tracker.snapshot(parcelId, NOW).orElseThrow();

        assertThat(snapshot.sensorFresh()).isTrue();
        assertThat(snapshot.weatherFresh()).isTrue();
        assertThat(snapshot.degraded()).isFalse();
        assertThat(snapshot.reason()).isNull();
    }

    @Test
    @DisplayName("la fraicheur meteo est suivie independamment de celle des capteurs")
    void weatherFreshnessTrackedIndependently() {
        tracker.recordSensorReading(parcelId, NOW.minus(Duration.ofMinutes(5)));
        tracker.recordWeather(parcelId, NOW.minus(Duration.ofHours(30)));

        CoverageSnapshot withOldWeather = tracker.snapshot(parcelId, NOW).orElseThrow();
        assertThat(withOldWeather.sensorFresh()).isTrue();
        assertThat(withOldWeather.weatherFresh()).isFalse();
        assertThat(withOldWeather.degraded()).isTrue();

        tracker.recordWeather(parcelId, NOW.minus(Duration.ofMinutes(2)));
        CoverageSnapshot recovered = tracker.snapshot(parcelId, NOW).orElseThrow();
        assertThat(recovered.sensorFresh()).isTrue();
        assertThat(recovered.weatherFresh()).isTrue();
        assertThat(recovered.degraded()).isFalse();
        assertThat(recovered.reason()).isNull();
    }

    @Test
    @DisplayName("les parcelles sont suivies separement")
    void parcelsAreTrackedSeparately() {
        UUID other = UUID.randomUUID();
        tracker.recordSensorReading(parcelId, NOW);
        tracker.recordWeather(parcelId, NOW);

        assertThat(tracker.snapshot(other, NOW)).isEmpty();
        assertThat(tracker.snapshots(NOW)).hasSize(1).containsKey(parcelId);
    }
}
