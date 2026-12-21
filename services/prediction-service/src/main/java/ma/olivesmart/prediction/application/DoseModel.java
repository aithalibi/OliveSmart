package ma.olivesmart.prediction.application;

import java.util.List;

/**
 * Moteur de prevision d'une famille de modeles.
 *
 * <p>Le service de prediction reste independant du runtime d'inference : une
 * implementation peut appeler un artefact MLflow, une autre appliquer le bilan
 * FAO-56 de repli. Le contrat ne depend que de la famille et de l'horizon.</p>
 */
public interface DoseModel {

    /** Famille de modele servie (LSTM, TCN, HYBRIDE, PHYSIQUE). */
    String famille();

    /**
     * Dose brute predite sur l'horizon.
     *
     * @param inputs signaux d'entree
     * @return dose brute en millimetres, avant bornage
     */
    double predict(FeatureVector inputs);

    /**
     * Vecteur d'entree normalise du modele.
     *
     * @param horizonDays       horizon en jours
     * @param et0SumMm          ET0 cumulee prevue
     * @param etcSumMm          ETc cumulee prevue
     * @param rainMm            pluie prevue cumulee
     * @param sensorHumidityPct humidite moyenne des sondes (%), null si indisponible
     * @param probeAgeDays      age du dernier releve, null si aucun
     * @param soilMoisturePct   humidite du sol issue du bilan, null si inconnue
     * @param tawMm             reserve utile du sol
     * @param rawRatio          fraction facilement utilisable
     * @param kc                coefficient cultural
     */
    /**
     * Moyennes et cumuls meteorologiques de la fenetre de prevision.
     *
     * <p>Fournies par le service de meteo lorsqu'elles sont disponibles. Sans
     * elles le modele reconstruit une meteo synthetique a partir de ET0, ce qui
     * degrade la fidelite des variables non physiques.</p>
     *
     * @param tmeanC   temperature moyenne (C)
     * @param tmaxC    temperature maximale (C)
     * @param tminC    temperature minimale (C)
     * @param rhPct    humidite relative moyenne (%)
     * @param u2Ms     vitesse du vent a 2 m (m/s)
     * @param rsMjM2   rayonnement solaire (MJ/m2/j)
     * @param rain7Mm  pluie cumulee sur 7 jours (mm)
     * @param rain14Mm pluie cumulee sur 14 jours (mm)
     * @param rain30Mm pluie cumulee sur 30 jours (mm)
     * @param dryDays  nombre de jours secs consecutifs
     */
    record Weather(
            double tmeanC,
            double tmaxC,
            double tminC,
            double rhPct,
            double u2Ms,
            double rsMjM2,
            double rain7Mm,
            double rain14Mm,
            double rain30Mm,
            double dryDays) {
    }

    record FeatureVector(
            int horizonDays,
            double et0SumMm,
            double etcSumMm,
            double rainMm,
            Double sensorHumidityPct,
            Long probeAgeDays,
            Double soilMoisturePct,
            double tawMm,
            double rawRatio,
            double kc,
            Weather weather) {

        /** Vecteur sans meteo reelle : le modele reconstruit les variables manquantes. */
        public FeatureVector(int horizonDays, double et0SumMm, double etcSumMm, double rainMm,
                             Double sensorHumidityPct, Long probeAgeDays, Double soilMoisturePct,
                             double tawMm, double rawRatio, double kc) {
            this(horizonDays, et0SumMm, etcSumMm, rainMm, sensorHumidityPct, probeAgeDays,
                    soilMoisturePct, tawMm, rawRatio, kc, null);
        }

        /** Empreinte stable du vecteur, utilisee pour tracer la prediction. */
        public String fingerprint() {
            return String.format("%.3f|%.3f|%.3f|%s|%s|%s|%.2f|%.2f|%.2f|%d",
                    et0SumMm, etcSumMm, rainMm,
                    sensorHumidityPct == null ? "na" : String.format("%.2f", sensorHumidityPct),
                    probeAgeDays == null ? "na" : probeAgeDays.toString(),
                    soilMoisturePct == null ? "na" : String.format("%.2f", soilMoisturePct),
                    tawMm, rawRatio, kc, horizonDays);
        }

        /** Vrai si une entree essentielle manque. */
        public boolean degraded() {
            return sensorHumidityPct == null || probeAgeDays == null;
        }

        /** Copie privee du vecteur, pour les listes. */
        public List<Double> numeric() {
            return List.of(et0SumMm, etcSumMm, rainMm, tawMm, rawRatio, kc);
        }
    }
}
