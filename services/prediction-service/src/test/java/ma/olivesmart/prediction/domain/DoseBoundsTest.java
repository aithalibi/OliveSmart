package ma.olivesmart.prediction.domain;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** Bornes de dose et calibration conforme. */
class DoseBoundsTest {

    @Test
    @DisplayName("Le plafond depend de l'horizon : 9 mm par jour")
    void capDependsOnHorizon() {
        assertThat(DoseBounds.capMm(3)).isEqualTo(27.0);
        assertThat(DoseBounds.capMm(7)).isEqualTo(63.0);
        assertThat(DoseBounds.capMm(14)).isEqualTo(126.0);
    }

    @Test
    @DisplayName("Une dose excessive est ramenee au plafond de l'horizon")
    void clampsToHorizonCap() {
        var bounded = DoseBounds.clamp(500.0, 10.0, 7);

        assertThat(bounded.doseMm()).isEqualTo(63.0);
        assertThat(bounded.highMm()).isEqualTo(63.0);
        assertThat(bounded.lowMm()).isEqualTo(53.0);
    }

    @Test
    @DisplayName("Une dose negative est ramenee a zero")
    void clampsNegativeToZero() {
        var bounded = DoseBounds.clamp(-4.0, 2.0, 7);

        assertThat(bounded.doseMm()).isZero();
        assertThat(bounded.lowMm()).isZero();
    }

    @Test
    @DisplayName("Le quantile interpole entre deux residus encadrants")
    void quantileInterpolates() {
        List<Double> residuals = List.of(1.0, 2.0, 3.0, 4.0, 10.0);

        // position = 0.5 * 4 = 2 -> exactement le troisieme residu
        assertThat(DoseBounds.quantile(residuals, 0.5)).isEqualTo(3.0);
        assertThat(DoseBounds.quantile(residuals, 0.9)).isCloseTo(7.6, within(1e-9));
    }

    @Test
    @DisplayName("Une calibration sans residu est refusee")
    void quantileRequiresResiduals() {
        assertThatThrownBy(() -> DoseBounds.quantile(List.of(), 0.9))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
