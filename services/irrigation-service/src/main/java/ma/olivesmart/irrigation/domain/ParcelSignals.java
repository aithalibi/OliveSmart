package ma.olivesmart.irrigation.domain;

import java.time.LocalDate;
import java.util.List;

import ma.olivesmart.irrigation.infrastructure.ProbeSnapshot;

/**
 * Jeu de signaux externes necessaires au calcul d'une dose, rassemble par
 * {@code application.SignalCollector} puis transmis au predicteur.
 *
 * @param parcelId       parcelle ciblee
 * @param horizonDays    horizon de la recommandation (3, 7 ou 14 jours)
 * @param weather        previsions journalieres, une entree par jour
 * @param sensorHumidity humidite moyenne des sondes (%), null si indisponible
 * @param waterQuotaM3Ha quota d'eau de la parcelle en m3/ha, null si inconnu
 * @param probe          dernier releve de sonde, jamais null
 * @param weatherStale   vrai si les previsions sont trop anciennes ou incompletes
 * @param degradation    raisons cumulees de degradation
 */
public record ParcelSignals(
        java.util.UUID parcelId,
        int horizonDays,
        List<DailyWeather> weather,
        Double sensorHumidity,
        Double waterQuotaM3Ha,
        ProbeSnapshot probe,
        boolean weatherStale,
        List<String> degradation
) {

    public ParcelSignals {
        weather = List.copyOf(weather);
        degradation = List.copyOf(degradation);
        probe = probe == null ? ProbeSnapshot.unavailable() : probe;
    }

    /** Vrai si aucun releve de sonde exploitable n'est disponible. */
    public boolean sensorStale() {
        return probe.measuredAt() == null;
    }

    /** Somme des pluies prevues sur l'horizon (mm). */
    public double rainSumMm() {
        return weather.stream().mapToDouble(DailyWeather::rainMm).sum();
    }

    /** Somme des ET0 prevues sur l'horizon (mm). */
    public double et0SumMm() {
        return weather.stream().mapToDouble(DailyWeather::et0Mm).sum();
    }

    /** Vrai si au moins une donnee d'entree est manquante ou perimee. */
    public boolean isDegraded() {
        return !degradation.isEmpty();
    }

    /** Date de debut de l'horizon, ou null si aucune prevision. */
    public LocalDate startDate() {
        return weather.isEmpty() ? null : weather.get(0).day();
    }
}

    /** Vrai si au moins une donnee d'entree est manquante ou perimee. */
