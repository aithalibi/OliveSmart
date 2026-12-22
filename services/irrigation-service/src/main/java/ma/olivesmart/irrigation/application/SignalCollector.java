package ma.olivesmart.irrigation.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import ma.olivesmart.common.domain.irrigation.DegradedReason;
import ma.olivesmart.irrigation.domain.DailyWeather;
import ma.olivesmart.irrigation.domain.ParcelSignals;
import ma.olivesmart.irrigation.infrastructure.ParcelPort;
import ma.olivesmart.irrigation.infrastructure.ParcelSnapshot;
import ma.olivesmart.irrigation.infrastructure.ProbeSnapshot;
import ma.olivesmart.irrigation.infrastructure.SensorPort;
import ma.olivesmart.irrigation.infrastructure.WeatherPort;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Rassemble les signaux externes d'une parcelle (meteo, sonde, quota).
 *
 * <p>Aucune panne amont ne fait echouer la collecte : les donnees manquantes
 * sont traduites en degradations explicites, que le service applicatif
 * transforme en mode de calcul degrade ou en blocage.</p>
 */
@Component
public class SignalCollector {

    private static final Logger log = LoggerFactory.getLogger(SignalCollector.class);

    private final WeatherPort weatherPort;
    private final SensorPort sensorPort;
    private final ParcelPort parcelPort;

    public SignalCollector(WeatherPort weatherPort, SensorPort sensorPort, ParcelPort parcelPort) {
        this.weatherPort = weatherPort;
        this.sensorPort = sensorPort;
        this.parcelPort = parcelPort;
    }

    /**
     * Collecte les signaux d'une fenetre prospective.
     *
     * @param parcelId    parcelle ciblee
     * @param horizonDays nombre de jours a venir
     * @param now         instant de reference
     * @return signaux jamais null
     */
    public SignalsView collectView(UUID parcelId, int horizonDays, Instant now) {
        ParcelSignals signals = collect(parcelId, horizonDays, now);
        return new SignalsView(
                signals.sensorHumidity(),
                signals.probe().measuredAt(),
                signals.weatherStale(),
                signals.probe().measuredAt() == null,
                signals.degradation());
    }

    /**
     * Etat synthetique des signaux, consomme par les vues de pilotage.
     *
     * @param sensorHumidity derniere humidite mesuree, null si sonde muette
     * @param probeMeasuredAt horodatage de la derniere mesure
     * @param weatherStale     couverture meteo insuffisante sur l'horizon
     * @param sensorStale      aucune mesure de sonde exploitable
     * @param degradation      motifs de degradation accumules
     */
    public record SignalsView(
            Double sensorHumidity,
            Instant probeMeasuredAt,
            boolean weatherStale,
            boolean sensorStale,
            List<String> degradation) {
    }

    public ParcelSignals collect(UUID parcelId, int horizonDays, Instant now) {
        LocalDate from = LocalDate.now();
        List<String> degradation = new ArrayList<>();

        List<DailyWeather> weather = safeForecast(parcelId, from, horizonDays);
        boolean weatherStale = weather.size() < horizonDays;
        if (weatherStale) {
            degradation.add(DegradedReason.WEATHER_STALE.name());
        }

        ProbeSnapshot probe = safeProbe(parcelId);
        if (probe.measuredAt() == null) {
            degradation.add(DegradedReason.SENSOR_STALE.name());
        }

        ParcelSnapshot parcel = safeParcel(parcelId);
        Double quota = parcel == null ? null : parcel.waterQuotaM3Ha();
        if (quota == null) {
            degradation.add("QUOTA_INCONNU");
        }

        return new ParcelSignals(parcelId, horizonDays, weather, probe.meanHumidityPct(), quota,
                probe, weatherStale, degradation);
    }

    /**
     * Collecte les signaux d'une fenetre passee, utilisee par le bilan hydrique.
     *
     * @param parcelId   parcelle ciblee
     * @param from       premier jour de la fenetre
     * @param windowDays nombre de jours
     * @return signaux jamais null
     */
    public ParcelSignals collectHistory(UUID parcelId, LocalDate from, int windowDays) {
        List<String> degradation = new ArrayList<>();
        List<DailyWeather> weather = safeForecast(parcelId, from, windowDays);
        if (weather.size() < windowDays) {
            degradation.add(DegradedReason.WEATHER_STALE.name());
        }
        ProbeSnapshot probe = safeProbe(parcelId);
        ParcelSnapshot parcel = safeParcel(parcelId);
        Double quota = parcel == null ? null : parcel.waterQuotaM3Ha();
        return new ParcelSignals(parcelId, windowDays, weather, probe.meanHumidityPct(), quota,
                probe, degradation.contains(DegradedReason.WEATHER_STALE.name()), degradation);
    }

    private List<DailyWeather> safeForecast(UUID parcelId, LocalDate from, int horizonDays) {
        try {
            List<DailyWeather> weather = weatherPort.fetch(parcelId, from, horizonDays);
            return weather == null ? List.of() : weather;
        } catch (RuntimeException e) {
            log.warn("Previsions indisponibles pour {} : {}", parcelId, e.toString());
            return List.of();
        }
    }

    private ProbeSnapshot safeProbe(UUID parcelId) {
        try {
            ProbeSnapshot probe = sensorPort.fetch(parcelId);
            return probe == null ? ProbeSnapshot.unavailable() : probe;
        } catch (RuntimeException e) {
            log.warn("Sondes indisponibles pour {} : {}", parcelId, e.toString());
            return ProbeSnapshot.unavailable();
        }
    }

    private ParcelSnapshot safeParcel(UUID parcelId) {
        try {
            return parcelPort.fetch(parcelId);
        } catch (RuntimeException e) {
            log.warn("Parcelle indisponible pour {} : {}", parcelId, e.toString());
            return ParcelSnapshot.unavailable();
        }
    }
}
