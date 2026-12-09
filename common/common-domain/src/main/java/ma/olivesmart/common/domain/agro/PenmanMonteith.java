package ma.olivesmart.common.domain.agro;

/**
 * Portage Java fidele de l'implementation FAO-56 du notebook OLV-3 (cellule 1. Fonctions FAO-56).
 *
 * <p>Reference : Allen R.G. et al., Crop evapotranspiration - Guidelines for computing crop water
 * requirements, FAO Irrigation and drainage paper 56, 1998.</p>
 *
 * <p>Entrees journalieres : T moy/max/min (degC), HR moyenne (%), vent a 2 m (m/s),
 * rayonnement solaire (MJ m-2 j-1). Sortie en mm/jour.</p>
 *
 * <p>Cette classe est volontairement sans etat et sans dependance Spring : elle appartient au
 * domaine pur et sert de reference unique a weather-service, forecast-service et
 * recommendation-service.</p>
 */
public final class PenmanMonteith {

    /** Constante de Stefan-Boltzmann (MJ K-4 m-2 j-1). */
    private static final double STEFAN_BOLTZMANN = 4.903e-9;
    /** Constante psychrometrique de reference (kPa/degC). */
    private static final double PSYCHROMETRIC_CONSTANT_FACTOR = 0.000665;

    private PenmanMonteith() {
    }

    /**
     * Pression atmospherique (kPa) en fonction de l'altitude.
     * P = 101.3 x ((293 - 0.0065 z) / 293) ^ 5.26
     */
    public static double pressure(double elevationM) {
        return 101.3 * Math.pow((293 - 0.0065 * elevationM) / 293, 5.26);
    }

    /** Constante psychrometrique gamma (kPa/degC). */
    public static double psychrometricConstant(double elevationM) {
        return PSYCHROMETRIC_CONSTANT_FACTOR * pressure(elevationM);
    }

    /** Pression de vapeur saturante (kPa) a la temperature donnee : es(T). */
    public static double saturationVapourPressure(double temperatureC) {
        return 0.6108 * Math.exp(17.27 * temperatureC / (temperatureC + 237.3));
    }

    /**
     * Rayonnement extraterrestre Ra (MJ m-2 j-1).
     * Ra = (24*60/pi) x Gsc x dr x [ws sin(phi) sin(delta) + cos(phi) cos(delta) sin(ws)]
     */
    public static double extraterrestrialRadiation(int dayOfYear) {
        return extraterrestrialRadiation(dayOfYear, 0.0);
    }

    public static double extraterrestrialRadiation(int dayOfYear, double latitudeDeg) {
        double phi = Math.toRadians(latitudeDeg);
        double dr = 1 + 0.033 * Math.cos(2 * Math.PI * dayOfYear / 365);
        double declination = 0.409 * Math.sin(2 * Math.PI * dayOfYear / 365 - 1.39);
        double ws = Math.acos(clamp(-Math.tan(phi) * Math.tan(declination), -1, 1));
        return (24 * 60 / Math.PI) * 0.0820 * dr
                * (ws * Math.sin(phi) * Math.sin(declination)
                + Math.cos(phi) * Math.cos(declination) * Math.sin(ws));
    }

    /**
     * Evapotranspiration de reference ET0 par Penman-Monteith FAO-56 (mm/jour).
     *
     * @param tmean   temperature moyenne journaliere (degC)
     * @param tmax    temperature maximale journaliere (degC)
     * @param tmin    temperature minimale journaliere (degC)
     * @param rh      humidite relative moyenne (%)
     * @param u2      vitesse du vent a 2 m (m/s)
     * @param rs      rayonnement solaire (MJ m-2 j-1)
     * @param doy     jour de l'annee (1-366)
     * @param lat     latitude (degres decimaux)
     * @param elev    altitude (m)
     * @return ET0 en mm/jour, jamais negative
     */
    public static double et0(double tmean, double tmax, double tmin, double rh,
                             double u2, double rs, int doy, double lat, double elev) {
        double p = pressure(elev);
        double gamma = PSYCHROMETRIC_CONSTANT_FACTOR * p;

        double es = (saturationVapourPressure(tmax) + saturationVapourPressure(tmin)) / 2;
        double ea = saturationVapourPressure(tmean) * rh / 100;
        double delta = 4098 * saturationVapourPressure(tmean) / Math.pow(tmean + 237.3, 2);

        double ra = extraterrestrialRadiation(doy, lat);
        double rso = (0.75 + 2e-5 * elev) * ra;

        double rn = 0.77 * rs
                - STEFAN_BOLTZMANN
                * ((Math.pow(tmax + 273.16, 4) + Math.pow(tmin + 273.16, 4)) / 2)
                * (0.34 - 0.14 * Math.sqrt(ea))
                * (1.35 * clamp(rs / rso, 0.3, 1.0) - 0.35);

        double numerator = 0.408 * delta * rn + gamma * 900 / (tmean + 273) * u2 * (es - ea);
        double denominator = delta + gamma * (1 + 0.34 * u2);

        return Math.max(numerator / denominator, 0);
    }

    /**
     * Pluie efficace (Pe) selon l'approximation FAO-56 utilisee dans le notebook :
     * Pe = P si P < 10 mm, sinon 10 + 0.6 x (P - 10).
     */
    public static double effectiveRainfall(double rainfallMm) {
        return rainfallMm < 10 ? rainfallMm : 10 + 0.6 * (rainfallMm - 10);
    }

    /**
     * Pluie efficace simplifiee retenue par la baseline operationnelle du notebook :
     * Pe = 0.8 x P lorsque P > 5 mm, sinon 0.
     */
    public static double operationalEffectiveRainfall(double rainfallMm) {
        return rainfallMm > 5 ? 0.8 * rainfallMm : 0.0;
    }

    /**
     * Coefficient cultural standard de l'olivier (variation saisonniere du notebook) :
     * Kc = 0.70 du 1er mai au 31 octobre, sinon 0.65.
     */
    public static double standardOliveKc(int dayOfYear) {
        return (dayOfYear >= 121 && dayOfYear <= 304) ? 0.70 : 0.65;
    }

    /** Evapotranspiration culturale ETc = Kc x ET0 (mm/jour). */
    public static double etc(double kc, double et0) {
        return kc * et0;
    }

    private static double clamp(double value, double min, double max) {
        return Math.min(Math.max(value, min), max);
    }
}
