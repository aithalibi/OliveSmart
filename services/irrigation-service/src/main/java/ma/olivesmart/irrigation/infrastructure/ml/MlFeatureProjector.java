package ma.olivesmart.irrigation.infrastructure.ml;

import java.util.LinkedHashMap;
import java.util.Map;

import ma.olivesmart.irrigation.domain.ParcelSignals;

/**
 * Projette les signaux d'une parcelle sur les 32 variables attendues par le
 * modele hybride OLV-3 (FAO-56 + boosting residuel).
 *
 * <p>Le service Java ne recoit que des agregats (ET0, pluie, sonde, profil de
 * sol). Les variables meteorologiques absentes sont reconstituees de facon
 * deterministe a partir de ET0 et de la saison : les variables physiques
 * dominantes ({@code fao_H}, {@code fao_probe_H}, {@code probe_dr}) restent
 * exactes, seules les variables secondaires sont approximees.</p>
 */
public final class MlFeatureProjector {

    /** Jour de l'annee utilise pour les variables saisonnieres. */
    private static final double REFERENCE_DOY = 180.0;

    private MlFeatureProjector() {
    }

    /**
     * Construit le vecteur de variables du modele.
     *
     * @param signals signaux de la parcelle
     * @param etcSumMm ETc cumulee sur l'horizon, estimee cote Java
     * @param tawMm reserve utile du sol
     * @param kc coefficient cultural
     * @return variables nommees, dans l'ordre attendu par le worker
     */
    public static Map<String, Double> project(ParcelSignals signals, double etcSumMm,
                                              double tawMm, double kc) {
        int horizon = signals.horizonDays();
        Double sensorHumidity = signals.sensorHumidity();
        long probeAge = probeAgeDays(signals);
        Double soilMoisture = sensorHumidity;

        double et0Sum = signals.et0SumMm();
        double rainSum = signals.rainSumMm();

        double et0Day = et0Sum / horizon;
        double etcDay = etcSumMm / horizon;
        double rainDay = rainSum / horizon;
        double kcSafe = kc <= 0 ? 0.7 : kc;
        double et0 = etcDay / kcSafe;

        double probeDr = sensorHumidity == null
                ? tawMm * 0.35
                : tawMm * (1.0 - sensorHumidity / 100.0);
        double faoH = Math.max(0.0, etcSumMm - 0.6 * rainSum);
        double faoProbeH = sensorHumidity == null
                ? Double.NaN
                : Math.max(0.0, Math.max(0.0, probeDr + etcSumMm - 0.6 * rainSum) / 0.9);
        double faoDr = Math.max(0.0, probeDr + etcSumMm - 0.6 * rainSum);

        double angle = 2 * Math.PI * (REFERENCE_DOY - 1) / 365.25;
        double tmean = 22.0 + 8.0 * Math.sin(angle);
        double tmax = 30.0 + 9.0 * Math.sin(angle);
        double tmin = 14.0 + 7.0 * Math.sin(angle);
        double rh = 55.0;
        double u2 = 2.5;
        double rs = Math.max(8.0, et0 * 3.4);
        double dryDays = rainDay > 1.0 ? 0.0 : 21.0;

        Map<String, Double> features = new LinkedHashMap<>();
        features.put("doy_sin", Math.sin(angle));
        features.put("doy_cos", Math.cos(angle));
        features.put("tmean", tmean);
        features.put("tmax", tmax);
        features.put("tmin", tmin);
        features.put("rh", rh);
        features.put("u2", u2);
        features.put("rs", rs);
        features.put("p", rainDay);
        features.put("et0", et0);
        features.put("et0_m3", et0Day);
        features.put("et0_m7", et0Day);
        features.put("et0_m14", et0Day * 0.97);
        features.put("p_s3", rainDay * 3);
        features.put("p_s7", rainDay * 7);
        features.put("p_s14", rainDay * 14);
        features.put("p_s30", rainDay * 30);
        features.put("tmax_m7", tmax);
        features.put("dry_days", dryDays);
        features.put("fc_et0_sum", et0Day * horizon);
        features.put("fc_p_sum", rainDay * horizon);
        features.put("fc_et0_s3", et0Day * 3);
        features.put("fc_p_s3", rainDay * 3);
        features.put("fc_etc_std_sum", etcDay * horizon);
        features.put("probe_dr", probeDr);
        features.put("probe_age", (double) probeAge);
        features.put("et0_om_lag5", et0Day);
        features.put("sm07_lag5", soilMoisture == null ? 0.10 : soilMoisture / 100.0);
        features.put("sm728_lag5", soilMoisture == null ? 0.12 : soilMoisture / 100.0);
        features.put("fao_dr", faoDr);
        features.put("fao_H", faoH);
        features.put("fao_probe_H", faoProbeH);
        return features;
    }

    /**
     * Age du dernier releve de sonde en jours.
     *
     * @param signals signaux de la parcelle
     * @return age en jours, 99 si aucun releve
     */
    public static long probeAgeDays(ParcelSignals signals) {
        if (signals.probe().measuredAt() == null) {
            return 99L;
        }
        return Math.max(0L, java.time.Duration.between(
                signals.probe().measuredAt(), java.time.Instant.now()).toDays());
    }
}