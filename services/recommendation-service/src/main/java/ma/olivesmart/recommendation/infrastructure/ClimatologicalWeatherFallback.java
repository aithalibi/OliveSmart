package ma.olivesmart.recommendation.infrastructure;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import ma.olivesmart.common.domain.agro.PenmanMonteith;
import ma.olivesmart.recommendation.domain.DailyWeather;

/**
 * Repli climatologique du Haouz (lat 31.63, alt 460 m).
 *
 * <p>Utilise uniquement lorsque forecast-service est injoignable. Les courbes
 * saisonnieres sont deterministes et exprimees en fonction du jour de l'annee,
 * ce qui garantit une reponse reproductible et suffisamment realiste pour que
 * le garde-fou de pluie et le bilan hydrique restent coherents.</p>
 */
public final class ClimatologicalWeatherFallback {

    private static final double LATITUDE = 31.63;
    private static final double ELEVATION = 460.0;

    /** Clearsky radiation factor: Rso = f * Ra. */
    private static final double CLEARSKY_FACTOR = 0.75 + 2e-5 * ELEVATION;

    private ClimatologicalWeatherFallback() {
    }

    /**
     * Construit un horizon climatologique.
     *
     * @param from        premier jour
     * @param horizonDays nombre de jours
     * @return previsions deterministes
     */
    public static List<DailyWeather> generate(LocalDate from, int horizonDays) {
        List<DailyWeather> days = new ArrayList<>(horizonDays);
        for (int i = 0; i < horizonDays; i++) {
            LocalDate day = from.plusDays(i);
            int doy = day.getDayOfYear();
            // En phase avec le maximum thermique du Haouz (mi-juillet, doy ~200).
            double seasonal = Math.cos(2 * Math.PI * (doy - 200) / 365.0);
            double tmean = 19.5 + 9.0 * seasonal;
            double tmax = tmean + 7.5;
            double tmin = tmean - 6.0;
            double rh = 62.0 - 12.0 * seasonal;
            double u2 = 2.4 + 0.6 * Math.abs(seasonal);
            double ra = PenmanMonteith.extraterrestrialRadiation(doy, LATITUDE);
            // Rs doit rester dans l'intervalle physique [0.3, 1.0] x Rso. En dessous,
            // le terme de rayonnement net s'inverse et l'ET0 devient aberrante.
            double rs = CLEARSKY_FACTOR * ra * (0.72 + 0.12 * seasonal);
            double et0 = PenmanMonteith.et0(tmean, tmax, tmin, rh, u2, rs, doy, LATITUDE, ELEVATION);
            days.add(new DailyWeather(day, round2(et0), round2(climatologicalRain(from, doy))));
        }
        return days;
    }

    /**
     * Pluie climatologique : nulle en ete, croissante en hiver, modulee par un
     * motif deterministe base sur la date pour eviter une serie parfaitement plate.
     */
    private static double climatologicalRain(LocalDate from, int doy) {
        double wetSeason = Math.max(0.0, Math.cos(2 * Math.PI * (doy - 20) / 365.0));
        double wave = Math.sin(doy * 1.7 + from.getYear());
        return wetSeason > 0.45 && wave > 0.2 ? 4.0 * wetSeason * wave : 0.0;
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
