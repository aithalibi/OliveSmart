package ma.olivesmart.common.domain.agro;

import ma.olivesmart.common.domain.exception.DomainException;

import java.util.Objects;

/**
 * Reserve utile du sol (Total Available Water). Le plan d'implementation impose
 * TAW dans [65, 110] mm et RAW = 0.5 x TAW.
 * RAW n'est jamais stocke ni saisi : il est toujours derive du TAW.
 */
public record SoilWaterCapacity(double tawMm, double rootDepthMm, SoilTexture texture) {

    public static final double TAW_MIN_MM = 65.0;
    public static final double TAW_MAX_MM = 110.0;
    public static final double RAW_RATIO = 0.5;

    public SoilWaterCapacity {
        if (!Double.isFinite(tawMm)) {
            throw new DomainException("SOIL_TAW_INVALID", "TAW doit etre un nombre fini (mm)");
        }
        if (tawMm < TAW_MIN_MM || tawMm > TAW_MAX_MM) {
            throw new DomainException("SOIL_TAW_OUT_OF_RANGE",
                    "TAW doit etre dans [%.0f, %.0f] mm, recu %.2f".formatted(TAW_MIN_MM, TAW_MAX_MM, tawMm));
        }
        if (!Double.isFinite(rootDepthMm) || rootDepthMm <= 0) {
            throw new DomainException("SOIL_ROOT_DEPTH_INVALID",
                    "La profondeur racinaire doit etre strictement positive");
        }
        Objects.requireNonNull(texture, "texture obligatoire");
    }

    /** Reserve facilement utilisable (Readily Available Water), derivee a 50 % du TAW. */
    public double rawMm() {
        return RAW_RATIO * tawMm;
    }

    /**
     * Coefficient de stress hydrique Ks (FAO-56) selon l'epuisement courant Dr.
     * Ks = 1 tant que Dr <= RAW, puis decroit lineairement jusqu'a 0 quand Dr atteint TAW.
     */
    public double stressCoefficient(double depletionMm) {
        double dr = clamp(depletionMm, 0.0, tawMm);
        if (dr <= rawMm()) {
            return 1.0;
        }
        return Math.max(0.0, (tawMm - dr) / (tawMm - rawMm()));
    }

    /**
     * Met a jour l'epuisement sur un pas de temps journalier (bilan hydrique FAO-56).
     * Dr(i) = Dr(i-1) + Ks x Kc x ET0 - Pe - I, borne dans [0, TAW].
     *
     * @param previousDepletionMm epuisement de la veille (Dr i-1)
     * @param kc                  coefficient cultural du jour
     * @param et0Mm               evapotranspiration de reference du jour
     * @param effectiveRainMm     pluie efficace du jour (Pe)
     * @param irrigationNetMm     irrigation nette du jour (I)
     * @return nouvel epuisement, borne dans [0, TAW]
     */
    public double nextDepletion(double previousDepletionMm, double kc, double et0Mm,
                                double effectiveRainMm, double irrigationNetMm) {
        double ks = stressCoefficient(previousDepletionMm);
        double withdrawal = ks * kc * et0Mm;
        double next = previousDepletionMm + withdrawal - effectiveRainMm - irrigationNetMm;
        return clamp(next, 0.0, tawMm);
    }

    private static double clamp(double value, double min, double max) {
        return Math.min(Math.max(value, min), max);
    }
}
