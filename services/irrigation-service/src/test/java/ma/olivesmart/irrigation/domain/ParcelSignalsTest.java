package ma.olivesmart.irrigation.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import ma.olivesmart.irrigation.infrastructure.ProbeSnapshot;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Regles du blocage sonde et de la formule cible du bilan hydrique. */
class ParcelSignalsTest {

    private static final Instant NOW = Instant.parse("2024-07-18T12:00:00Z");

    @Test
    @DisplayName("Un releve de la veille reste dans le seuil de 3 jours")
    void recentProbeIsNotStale() {
        ProbeSnapshot probe = ProbeSnapshot.fresh(28.0, NOW.minusSeconds(86_400L), UUID.randomUUID());

        assertThat(probe.stale(NOW, 3)).isFalse();
        assertThat(probe.ageDays(NOW)).isEqualTo(1L);
    }

    @Test
    @DisplayName("Un releve de 4 jours declenche le blocage a seuil de 3 jours")
    void oldProbeIsStale() {
        ProbeSnapshot probe = ProbeSnapshot.fresh(28.0, NOW.minusSeconds(4 * 86_400L), UUID.randomUUID());

        assertThat(probe.stale(NOW, 3)).isTrue();
    }

    @Test
    @DisplayName("Une sonde indisponible est toujours perimee")
    void unavailableProbeIsStale() {
        assertThat(ProbeSnapshot.unavailable().stale(NOW, 3)).isTrue();
        assertThat(ProbeSnapshot.unavailable().ageDays(NOW)).isEqualTo(Long.MAX_VALUE);
    }

    @Test
    @DisplayName("Les signaux agregent pluie et ET0 de l'horizon")
    void aggregatesWeather() {
        LocalDate start = LocalDate.of(2024, 7, 18);
        ParcelSignals signals = new ParcelSignals(UUID.randomUUID(), 2,
                List.of(new DailyWeather(start, 6.0, 2.0), new DailyWeather(start.plusDays(1), 7.0, 1.0)),
                25.0, 4000.0, ProbeSnapshot.fresh(25.0, NOW, UUID.randomUUID()), false, List.of());

        assertThat(signals.et0SumMm()).isEqualTo(13.0);
        assertThat(signals.rainSumMm()).isEqualTo(3.0);
        assertThat(signals.startDate()).isEqualTo(start);
        assertThat(signals.isDegraded()).isFalse();
    }

    @Test
    @DisplayName("La cible applique y = (1/eta)·max(0, Dr + ETc - Pe - D*)")
    void targetFollowsReportFormula() {
        // 30 + 40 - 10 - 20 = 40 ; 40 / 0.9 = 44.44
        assertThat(BilanHydrique.cibleMm(30.0, 40.0, 10.0, 20.0, 0.9)).isCloseTo(44.44, within(0.01));
    }

    @Test
    @DisplayName("La cible est nulle quand le deficit ne depasse pas D*")
    void targetIsZeroBelowThreshold() {
        assertThat(BilanHydrique.cibleMm(5.0, 10.0, 5.0, 20.0, 0.9)).isZero();
    }
}
