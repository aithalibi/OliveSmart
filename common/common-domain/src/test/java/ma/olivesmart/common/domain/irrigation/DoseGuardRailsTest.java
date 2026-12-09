package ma.olivesmart.common.domain.irrigation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class DoseGuardRailsTest {

    @Nested
    @DisplayName("Cas nominal")
    class Nominal {

        @Test
        @DisplayName("une dose raisonnable traverse les regles sans modification")
        void dosePassesThrough() {
            DoseOutcome outcome = DoseGuardRails.apply(18.4, 7, BusinessContext.defaults());

            assertThat(outcome.doseMm()).isEqualTo(18.4);
            assertThat(outcome.flags()).isEmpty();
            assertThat(outcome.doseM3PerHa()).isCloseTo(184.0, within(1e-9));
            assertThat(outcome.wasCapped()).isFalse();
        }
    }

    @Nested
    @DisplayName("Plafond de debit systeme")
    class SystemCap {

        @Test
        @DisplayName("une dose au-dela de 9 mm/j x horizon est plafonnee")
        void doseIsCapped() {
            DoseOutcome outcome = DoseGuardRails.apply(80.0, 7, BusinessContext.defaults());

            assertThat(outcome.doseMm()).isEqualTo(63.0);
            assertThat(outcome.flags()).containsExactly(DoseRuleFlag.PLAFOND_DEBIT_SYSTEME);
            assertThat(outcome.wasCapped()).isTrue();
        }

        @Test
        @DisplayName("le plafond suit l'horizon : 9 x 3 = 27 mm a horizon 3")
        void capFollowsHorizon() {
            assertThat(DoseGuardRails.apply(80.0, 3, BusinessContext.defaults()).doseMm()).isEqualTo(27.0);
            // A horizon 14 le plafond vaut 126 mm : une dose de 150 mm y est ramenee.
            assertThat(DoseGuardRails.apply(150.0, 14, BusinessContext.defaults()).doseMm()).isEqualTo(126.0);
        }

        @Test
        @DisplayName("une dose exactement au plafond n'est pas modifiee ni signalee")
        void exactCapIsNotFlagged() {
            DoseOutcome outcome = DoseGuardRails.apply(63.0, 7, BusinessContext.defaults());

            assertThat(outcome.doseMm()).isEqualTo(63.0);
            assertThat(outcome.flags()).isEmpty();
        }
    }

    @Nested
    @DisplayName("Pluie prevue")
    class ForecastRain {

        @Test
        @DisplayName("une pluie prevue de 15 mm ou plus divise la dose par deux")
        void rainHalvesDose() {
            BusinessContext ctx = new BusinessContext(9.0, 16.0, 15.0, null, 2.0);
            DoseOutcome outcome = DoseGuardRails.apply(20.0, 7, ctx);

            assertThat(outcome.doseMm()).isEqualTo(10.0);
            assertThat(outcome.flags()).containsExactly(DoseRuleFlag.PLUIE_PREVUE_DOSE_REDUITE);
        }

        @Test
        @DisplayName("une pluie prevue sous le seuil ne change rien")
        void rainBelowThresholdIgnored() {
            BusinessContext ctx = new BusinessContext(9.0, 14.9, 15.0, null, 2.0);
            DoseOutcome outcome = DoseGuardRails.apply(20.0, 7, ctx);

            assertThat(outcome.doseMm()).isEqualTo(20.0);
            assertThat(outcome.flags()).isEmpty();
        }
    }

    @Nested
    @DisplayName("Quota d'eau")
    class WaterQuota {

        @Test
        @DisplayName("un quota de 150 m3/ha plafonne la dose a 15 mm")
        void quotaCapsDose() {
            BusinessContext ctx = new BusinessContext(9.0, 0.0, 15.0, 150.0, 2.0);
            DoseOutcome outcome = DoseGuardRails.apply(40.0, 7, ctx);

            assertThat(outcome.doseMm()).isEqualTo(15.0);
            assertThat(outcome.flags()).contains(DoseRuleFlag.QUOTA_EAU_ATTEINT);
        }

        @Test
        @DisplayName("un quota suffisant ne modifie pas la dose")
        void quotaNotReached() {
            BusinessContext ctx = new BusinessContext(9.0, 0.0, 15.0, 500.0, 2.0);
            DoseOutcome outcome = DoseGuardRails.apply(20.0, 7, ctx);

            assertThat(outcome.doseMm()).isEqualTo(20.0);
            assertThat(outcome.flags()).isEmpty();
        }
    }

    @Nested
    @DisplayName("Dose negligeable")
    class NegligibleDose {

        @Test
        @DisplayName("une dose sous 2 mm est ramenee a zero, sans irrigation")
        void negligibleDoseBecomesZero() {
            DoseOutcome outcome = DoseGuardRails.apply(1.5, 7, BusinessContext.defaults());

            assertThat(outcome.doseMm()).isZero();
            assertThat(outcome.flags()).containsExactly(DoseRuleFlag.DOSE_NEGLIGEABLE);
            assertThat(outcome.isNegligible()).isTrue();
        }
    }

    @Nested
    @DisplayName("Ordre des regles")
    class RuleOrdering {

        @Test
        @DisplayName("debit limite a 4 mm/j cumule avec pluie prevue : plafond puis division")
        void capThenHalf() {
            BusinessContext ctx = new BusinessContext(4.0, 20.0, 15.0, null, 2.0);
            DoseOutcome outcome = DoseGuardRails.apply(30.0, 7, ctx);

            // 30 -> plafonne a 4*7=28 -> divise par 2 = 14
            assertThat(outcome.doseMm()).isEqualTo(14.0);
            assertThat(outcome.flags()).containsExactly(
                    DoseRuleFlag.PLAFOND_DEBIT_SYSTEME,
                    DoseRuleFlag.PLUIE_PREVUE_DOSE_REDUITE);
        }

        @Test
        @DisplayName("quota puis dose negligeable : drapeaux dans l'ordre du pipeline")
        void quotaThenNegligible() {
            BusinessContext ctx = new BusinessContext(9.0, 0.0, 15.0, 15.0, 2.0);
            DoseOutcome outcome = DoseGuardRails.apply(30.0, 7, ctx);

            // 30 -> quota 15 m3/ha = 1.5 mm -> sous 2 mm => 0
            assertThat(outcome.doseMm()).isZero();
            assertThat(outcome.flags()).containsExactly(
                    DoseRuleFlag.QUOTA_EAU_ATTEINT,
                    DoseRuleFlag.DOSE_NEGLIGEABLE);
        }
    }

    @Nested
    @DisplayName("Robustesse des entrees")
    class InputSanitisation {

        @Test
        @DisplayName("une dose negative est traitee comme zero")
        void negativeDoseSanitised() {
            DoseOutcome outcome = DoseGuardRails.apply(-5.0, 7, BusinessContext.defaults());

            assertThat(outcome.doseMm()).isZero();
            assertThat(outcome.flags()).containsExactly(DoseRuleFlag.DOSE_NEGLIGEABLE);
        }

        @Test
        @DisplayName("une dose NaN est traitee comme zero")
        void nanDoseSanitised() {
            DoseOutcome outcome = DoseGuardRails.apply(Double.NaN, 7, BusinessContext.defaults());
            assertThat(outcome.doseMm()).isZero();
        }

        @Test
        @DisplayName("clipToHorizon borne sans appliquer les autres regles")
        void clipToHorizonBounded() {
            assertThat(DoseGuardRails.clipToHorizon(100.0, 7)).isEqualTo(63.0);
            assertThat(DoseGuardRails.clipToHorizon(-3.0, 7)).isZero();
            assertThat(DoseGuardRails.clipToHorizon(10.0, 7)).isEqualTo(10.0);
        }

        @Test
        @DisplayName("doseM3PerHa convertit 1 mm en 10 m3/ha")
        void cubicMetresConversion() {
            DoseOutcome outcome = new DoseOutcome(12.5, List.of());
            assertThat(outcome.doseM3PerHa()).isCloseTo(125.0, within(1e-9));
        }
    }
}
