package ma.olivesmart.common.domain.irrigation;

/** Constantes agronomiques et systeme issues du notebook OLV-3 et du PDF d'architecture. */
public final class IrrigationConstants {

    /** Plafond de debit systeme : 9 mm par jour. */
    public static final double MAX_MM_PER_DAY = 9.0;

    /** Seuil de pluie prevue au-dela duquel la dose est reduite de moitie. */
    public static final double RAIN_SKIP_MM = 15.0;

    /** Dose minimale en dessous de laquelle aucune irrigation n'est prescrite. */
    public static final double MIN_DOSE_MM = 2.0;

    /**
     * Plafond agronomique d'une recommandation, exprime en multiples du debit
     * systeme et de l'horizon : {@code 9 mm/j x horizon}.
     *
     * @param horizonDays horizon retenu (3, 7 ou 14 jours)
     * @return dose maximale autorisee en millimetres
     */
    public static double doseCapMm(int horizonDays) {
        return MAX_MM_PER_DAY * horizonDays;
    }

    /** Seuil de declenchement D* du bilan hydrique (mm). */
    public static final double D_STAR_MM = 20.0;

    /** Efficience d'application du systeme d'irrigation. */
    public static final double APPLICATION_EFFICIENCY = 0.9;

    /** 1 mm sur 1 hectare equivaut a 10 m3. */
    public static final double MM_TO_M3_PER_HA = 10.0;

    /** Age maximal (jours) d'un releve de sonde au-dela duquel la sonde est perimee. */
    public static final int PROBE_MAX_AGE_DAYS = 3;

    /** Horizons de prevision supportes (jours). */
    public static final int[] SUPPORTED_HORIZONS = {3, 7, 14};

    /** Horizon par defaut. */
    public static final int DEFAULT_HORIZON = 7;

    private IrrigationConstants() {
    }

    public static boolean isSupportedHorizon(int horizonDays) {
        for (int h : SUPPORTED_HORIZONS) {
            if (h == horizonDays) {
                return true;
            }
        }
        return false;
    }
}
