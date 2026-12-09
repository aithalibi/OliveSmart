package ma.olivesmart.sensor.domain;

import ma.olivesmart.common.domain.exception.DomainException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReadingFreshnessTest {

    private static final int MAX_AGE_DAYS = 3;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 5, 20, 12, 0, 0);

    @Nested
    @DisplayName("decision de peremption")
    class Staleness {

        @Test
        @DisplayName("un releve exactement a la borne reste frais")
        void exactlyAtBoundaryIsFresh() {
            ReadingFreshness freshness = ReadingFreshness.of(NOW.minusDays(MAX_AGE_DAYS), NOW, MAX_AGE_DAYS);

            assertThat(freshness.isStale()).isFalse();
            assertThat(freshness.isFresh()).isTrue();
        }

        @Test
        @DisplayName("une seconde de plus rend le releve perime")
        void oneSecondOlderIsStale() {
            ReadingFreshness freshness = ReadingFreshness.of(NOW.minusDays(MAX_AGE_DAYS).minusSeconds(1),
                    NOW, MAX_AGE_DAYS);

            assertThat(freshness.isStale()).isTrue();
            assertThat(freshness.isFresh()).isFalse();
        }

        @Test
        @DisplayName("un releve absent est toujours perime")
        void nullReadingIsStale() {
            ReadingFreshness freshness = ReadingFreshness.of(null, NOW, MAX_AGE_DAYS);

            assertThat(freshness.hasReading()).isFalse();
            assertThat(freshness.isStale()).isTrue();
            assertThat(freshness.ageHours()).isZero();
        }

        @Test
        @DisplayName("un releve recent expose un age en heures arrondi au superieur")
        void recentReadingHasAgeInHours() {
            ReadingFreshness freshness = ReadingFreshness.of(NOW.minusHours(5).minusMinutes(1), NOW, MAX_AGE_DAYS);

            assertThat(freshness.ageHours()).isEqualTo(6L);
            assertThat(freshness.isStale()).isFalse();
        }
    }

    @Nested
    @DisplayName("validation de l'humidite")
    class HumidityValidation {

        @Test
        void rejectsNegativeHumidity() {
            assertThatThrownBy(() -> ReadingFreshness.validateHumidity(-1.0))
                    .isInstanceOf(DomainException.class)
                    .hasMessageContaining("0 et 100");
        }

        @Test
        void rejectsHumidityAboveHundred() {
            assertThatThrownBy(() -> ReadingFreshness.validateHumidity(101.0))
                    .isInstanceOf(DomainException.class)
                    .hasMessageContaining("0 et 100");
        }

        @Test
        void acceptsBounds() {
            ReadingFreshness.validateHumidity(0.0);
            ReadingFreshness.validateHumidity(100.0);
            ReadingFreshness.validateHumidity(42.5);
        }
    }
}
