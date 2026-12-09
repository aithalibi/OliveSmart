package ma.olivesmart.common.domain.agro;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class PenmanMonteithTest {

    private static final double LAT = 31.63;
    private static final double ELEV = 460.0;

    @Nested
    @DisplayName("Constantes physiques FAO-56")
    class PhysicalConstants {

        @Test
        @DisplayName("pression atmospherique au niveau de la mer vaut 101.3 kPa")
        void pressureAtSeaLevel() {
            assertThat(PenmanMonteith.pressure(0)).isCloseTo(101.3, within(1e-6));
        }

        @Test
        @DisplayName("pression atmospherique decroit avec l'altitude")
        void pressureDecreasesWithAltitude() {
            assertThat(PenmanMonteith.pressure(ELEV)).isLessThan(PenmanMonteith.pressure(0));
        }

        @Test
        @DisplayName("pression de vapeur saturante a 20 degC vaut 2.338 kPa")
        void saturationVapourPressureAt20() {
            assertThat(PenmanMonteith.saturationVapourPressure(20.0)).isCloseTo(2.338, within(1e-3));
        }
    }

    @Nested
    @DisplayName("Rayonnement extraterrestre Ra")
    class ExtraterrestrialRadiation {

        @Test
        @DisplayName("equinoxe a l'equateur : Ra proche de 37.9 MJ/m2/j")
        void raAtEquatorEquinox() {
            assertThat(PenmanMonteith.extraterrestrialRadiation(81, 0.0)).isCloseTo(37.9, within(0.5));
        }

        @Test
        @DisplayName("Ra est maximal au solstice d'ete dans l'hemisphere nord")
        void raMaxAtSummerSolstice() {
            double solstice = PenmanMonteith.extraterrestrialRadiation(172, LAT);
            double equinox = PenmanMonteith.extraterrestrialRadiation(81, LAT);
            assertThat(solstice).isGreaterThan(equinox);
        }

        @Test
        @DisplayName("Ra a l'equinoxe vaut 32.24 MJ/m2/j a la latitude du Haouz")
        void raAtHaouzEquinox() {
            assertThat(PenmanMonteith.extraterrestrialRadiation(81, LAT)).isCloseTo(32.2435, within(1e-3));
        }

        @Test
        @DisplayName("Ra au solstice d'ete vaut 41.34 MJ/m2/j a la latitude du Haouz")
        void raAtHaouzSolstice() {
            assertThat(PenmanMonteith.extraterrestrialRadiation(172, LAT)).isCloseTo(41.3423, within(1e-3));
        }
    }

    @Nested
    @DisplayName("ET0 Penman-Monteith")
    class Et0 {

        @Test
        @DisplayName("ET0 reste toujours positive ou nulle")
        void neverNegative() {
            double et0 = PenmanMonteith.et0(2.0, 5.0, -1.0, 95.0, 0.2, 2.0, 15, LAT, ELEV);
            assertThat(et0).isGreaterThanOrEqualTo(0.0);
        }

        @Test
        @DisplayName("ET0 est plus elevee en ete qu'en hiver, a conditions radiatives egales")
        void higherInSummer() {
            double summer = PenmanMonteith.et0(28.0, 38.0, 19.0, 45.0, 3.0, 26.0, 200, LAT, ELEV);
            double winter = PenmanMonteith.et0(12.0, 18.0, 5.0, 70.0, 2.0, 11.0, 20, LAT, ELEV);
            assertThat(summer).isGreaterThan(winter);
        }

        /**
         * Valeurs de reference calculees avec l'implementation du notebook OLV-3 (cellule 7).
         * Ce test est le garde-fou contre une faute de portage.
         */
        @ParameterizedTest(name = "doy={0} T={1}/{2}/{3} RH={4} u2={5} Rs={6} -> ET0={7}")
        @CsvSource({
                "200, 28.0, 38.0, 19.0, 45.0, 3.0, 28.0, 8.533441",
                "20,  12.0, 18.0,  5.0, 70.0, 2.0, 11.0, 1.850970",
                "120, 22.0, 30.0, 14.0, 55.0, 2.5, 24.0, 5.769417",
                "210, 32.0, 42.0, 22.0, 35.0, 4.0, 30.0, 11.015229"
        })
        @DisplayName("ET0 reproduit les valeurs de reference du notebook")
        void matchesNotebookReference(int doy, double tmean, double tmax, double tmin,
                                      double rh, double u2, double rs, double expected) {
            double et0 = PenmanMonteith.et0(tmean, tmax, tmin, rh, u2, rs, doy, LAT, ELEV);
            assertThat(et0).isCloseTo(expected, within(1e-3));
        }
    }

    @Nested
    @DisplayName("Pluie efficace")
    class Rainfall {

        @Test
        @DisplayName("Pe = P sous 10 mm (FAO-56)")
        void belowTenMm() {
            assertThat(PenmanMonteith.effectiveRainfall(6.0)).isEqualTo(6.0);
        }

        @Test
        @DisplayName("Pe = 10 + 0.6 x (P - 10) au-dela de 10 mm")
        void aboveTenMm() {
            assertThat(PenmanMonteith.effectiveRainfall(20.0)).isCloseTo(16.0, within(1e-9));
        }

        @Test
        @DisplayName("pluie operationnelle nulle sous 5 mm")
        void operationalBelowThreshold() {
            assertThat(PenmanMonteith.operationalEffectiveRainfall(4.0)).isZero();
            assertThat(PenmanMonteith.operationalEffectiveRainfall(10.0)).isCloseTo(8.0, within(1e-9));
        }
    }

    @Nested
    @DisplayName("Coefficient cultural de l'olivier")
    class CropCoefficient {

        @Test
        @DisplayName("Kc vaut 0.70 du 1er mai au 31 octobre")
        void summerKc() {
            assertThat(PenmanMonteith.standardOliveKc(200)).isEqualTo(0.70);
            assertThat(PenmanMonteith.standardOliveKc(121)).isEqualTo(0.70);
            assertThat(PenmanMonteith.standardOliveKc(304)).isEqualTo(0.70);
        }

        @Test
        @DisplayName("Kc vaut 0.65 hors saison de vegetation")
        void winterKc() {
            assertThat(PenmanMonteith.standardOliveKc(120)).isEqualTo(0.65);
            assertThat(PenmanMonteith.standardOliveKc(305)).isEqualTo(0.65);
        }

        @Test
        @DisplayName("ETc = Kc x ET0")
        void etcProduct() {
            assertThat(PenmanMonteith.etc(0.70, 5.0)).isCloseTo(3.5, within(1e-9));
        }
    }
}
