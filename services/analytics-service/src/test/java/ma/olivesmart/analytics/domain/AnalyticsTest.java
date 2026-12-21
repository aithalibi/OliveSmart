package ma.olivesmart.analytics.domain;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AnalyticsTest {

    private static PaireObservation paire(double observed, double predicted, double low,
                                          double high) {
        return new PaireObservation(UUID.randomUUID(), observed, predicted, low, high,
                java.time.LocalDate.of(2025, 7, 1));
    }

    @Test
    void emptySampleYieldsZeroedIndicators() {
        IndicateurQualite q = IndicateurQualite.of(List.of());

        assertThat(q.sampleSize()).isZero();
        assertThat(q.rmseMm()).isZero();
        assertThat(q.coveragePct()).isZero();
    }

    @Test
    void rmseMaeAndBiasFollowTheRawDefinitions() {
        List<PaireObservation> paires = List.of(
                paire(10.0, 8.0, 6.0, 10.0),
                paire(12.0, 14.0, 10.0, 18.0));

        IndicateurQualite q = IndicateurQualite.of(paires);

        // erreurs +2 et -2 : RMSE = MAE = 2, biais nul
        assertThat(q.rmseMm()).isEqualTo(2.0);
        assertThat(q.maeMm()).isEqualTo(2.0);
        assertThat(q.biasMm()).isEqualTo(0.0);
        assertThat(q.coveragePct()).isEqualTo(100.0);
        assertThat(q.sampleSize()).isEqualTo(2);
    }

    @Test
    void coverageCountsOnlyObservationsInsideTheInterval() {
        List<PaireObservation> paires = List.of(
                paire(9.0, 9.0, 5.0, 12.0),
                paire(15.0, 9.0, 5.0, 12.0),
                paire(4.0, 9.0, 5.0, 12.0),
                paire(5.0, 9.0, 5.0, 12.0));

        IndicateurQualite q = IndicateurQualite.of(paires);

        // bornes incluses
        assertThat(q.coveragePct()).isEqualTo(50.0);
        assertThat(q.meanWidthMm()).isEqualTo(7.0);
    }

    @Test
    void identicalDistributionsAreNotConsideredDrifted() {
        List<Double> reference = new ArrayList<>();
        List<Double> recent = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            double value = (i - 20) / 4.0;
            reference.add(value);
            recent.add(value);
        }

        MesureDerive measure = MesureDerive.of(reference, recent, 0.01);

        assertThat(measure.statistic()).isZero();
        assertThat(measure.pValue()).isEqualTo(1.0);
        assertThat(measure.significant()).isFalse();
        assertThat(measure.sampleSize()).isEqualTo(80);
    }

    @Test
    void shiftedDistributionsAreDetectedAsDrift() {
        List<Double> reference = new ArrayList<>();
        List<Double> recent = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            reference.add((i - 20) / 4.0);
            recent.add((i - 20) / 4.0 + 12.0);
        }

        MesureDerive measure = MesureDerive.of(reference, recent, 0.01);

        assertThat(measure.statistic()).isEqualTo(1.0);
        assertThat(measure.pValue()).isLessThan(0.01);
        assertThat(measure.significant()).isTrue();
    }

    @Test
    void driftNeedsBothWindows() {
        MesureDerive measure = MesureDerive.of(List.of(1.0, 2.0), List.of(), 0.01);

        assertThat(measure.significant()).isFalse();
        assertThat(measure.pValue()).isEqualTo(1.0);
    }
}
