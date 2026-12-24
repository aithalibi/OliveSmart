package ma.olivesmart.farm.application;

import ma.olivesmart.common.domain.agro.PenmanMonteith;
import ma.olivesmart.farm.domain.DailyForecast;
import ma.olivesmart.farm.domain.MeasureSource;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Prevision climatologique deterministe pour la plaine du Haouz.
 *
 * <p>Aucun appel reseau : les variables sont reconstituees par des sinusoides
 * saisonnieres calibrees sur le climat de Marrakech (lat 31.63, alt. 460 m),
 * puis l'ET0 est calculee par Penman-Monteith FAO-56. La pluie provient d'un
 * generateur pseudo-aleatoire seede par parcelle et jour, ce qui garantit des
 * resultats reproductibles.</p>
 *
 * <p>Ces valeurs sont <strong>estimees</strong> : elles portent
 * {@link MeasureSource#ESTIMATED} et l'API les expose comme telles. Le passage a
 * un fournisseur meteo reel ne demande que de remplacer ce bean.</p>
 */
@Component
public class ClimatologicalForecastProvider {

    private static final double LATITUDE = 31.63;
    private static final double ELEVATION_M = 460.0;

    private static final double MEAN_TEMP = 19.5;
    private static final double TEMP_AMPLITUDE = 8.0;
    private static final int WARMEST_DOY = 203;
    private static final double DIURNAL_RANGE = 12.0;

    private static final double MEAN_HUMIDITY = 57.0;
    private static final double HUMIDITY_AMPLITUDE = 13.0;

    private static final double MEAN_WIND = 2.5;
    private static final double WIND_AMPLITUDE = 0.8;

    private static final double ANNUAL_RAIN_MM = 240.0;
    private static final int RAINIEST_DOY = 40;

    /** Horizon maximal servi, aligne sur les horizons du modele (3, 7, 14). */
    public static final int MAX_HORIZON_DAYS = 14;

    /** Previsions estimees pour {@code horizonDays} jours a partir de {@code from}. */
    public List<DailyForecast> forecast(UUID parcelId, LocalDate from, int horizonDays) {
        int horizon = Math.min(Math.max(horizonDays, 1), MAX_HORIZON_DAYS);
        List<DailyForecast> points = new ArrayList<>(horizon);
        for (int offset = 0; offset < horizon; offset++) {
            points.add(point(parcelId, from.plusDays(offset)));
        }
        return points;
    }

    private DailyForecast point(UUID parcelId, LocalDate day) {
        int doy = day.getDayOfYear();
        double phase = 2 * Math.PI * (doy - WARMEST_DOY) / 365.0;

        double tmean = MEAN_TEMP + TEMP_AMPLITUDE * Math.cos(phase);
        double tmax = tmean + DIURNAL_RANGE / 2;
        double tmin = tmean - DIURNAL_RANGE / 2;

        double humidity = clamp(MEAN_HUMIDITY + HUMIDITY_AMPLITUDE * Math.cos(phase), 15, 95);
        double wind = clamp(MEAN_WIND + WIND_AMPLITUDE * Math.cos(phase + 0.6), 0.5, 9.0);

        double clearSkySolar = clamp(0.75 * PenmanMonteith.extraterrestrialRadiation(doy, LATITUDE), 3, 30);
        double cloudiness = clamp(0.55 * Math.cos(phase), 0, 0.6);
        double solar = clamp(clearSkySolar * (1 - 0.5 * cloudiness), 1, 30);

        double rain = rainMm(parcelId, day, doy);
        double et0 = PenmanMonteith.et0(tmean, tmax, tmin, humidity, wind, solar, doy, LATITUDE,
                ELEVATION_M);

        return new DailyForecast(parcelId, day, round(tmin), round(tmax), round(humidity),
                round(wind), round(solar), round(rain), round(et0), MeasureSource.ESTIMATED);
    }

    /** Probabilite de pluie saisonniere multipliee par un tirage reproductible. */
    private double rainMm(UUID parcelId, LocalDate day, int doy) {
        double wetness = 0.5 + 0.5 * Math.cos(2 * Math.PI * (doy - RAINIEST_DOY) / 365.0);
        double dailyProb = 0.06 + 0.20 * wetness;
        double seasonalShare = (1 + Math.cos(2 * Math.PI * (doy - RAINIEST_DOY) / 365.0)) / 2;
        double expectedDaily = ANNUAL_RAIN_MM * (0.3 + 1.4 * seasonalShare) / 365.0;

        Random random = new Random(seed(parcelId, day));
        double draw = random.nextDouble();
        if (draw >= dailyProb) {
            return 0.0;
        }
        double intensity = -Math.log(1 - random.nextDouble() * 0.99);
        return Math.min(expectedDaily * 2.5 * intensity, 40.0);
    }

    private static long seed(UUID parcelId, LocalDate day) {
        long hash = parcelId.getMostSignificantBits() * 31L + parcelId.getLeastSignificantBits();
        hash = hash * 31L + day.toEpochDay();
        hash ^= (hash >>> 33);
        hash *= 0xff51afd7ed558ccdL;
        hash ^= (hash >>> 33);
        return hash;
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static double clamp(double value, double min, double max) {
        return Math.min(Math.max(value, min), max);
    }
}
