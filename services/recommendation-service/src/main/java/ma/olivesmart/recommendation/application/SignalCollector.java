package ma.olivesmart.recommendation.application;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import ma.olivesmart.common.domain.irrigation.DegradedReason;
import ma.olivesmart.recommendation.domain.DailyWeather;
import ma.olivesmart.recommendation.domain.ParcelSignals;
import ma.olivesmart.recommendation.infrastructure.ParcelPort;
import ma.olivesmart.recommendation.infrastructure.ParcelSnapshot;
import ma.olivesmart.recommendation.infrastructure.ProbeSnapshot;
import ma.olivesmart.recommendation.infrastructure.SensorPort;
import ma.olivesmart.recommendation.infrastructure.WeatherPort;

import org.springframework.stereotype.Component;

/**
 * Rassemble les signaux d'entree (meteo, sondes, quota) en un {@link ParcelSignals}.
 *
 * <p>Aucune panne amont ne remonte : chaque source manquante ajoute une raison de
 * degradation, ce qui permet de repondre quand meme avec la fiabilite DEGRADED.</p>
 */
@Component
public class SignalCollector {

    private final WeatherPort weatherPort;
    private final SensorPort sensorPort;
    private final ParcelPort parcelPort;

    public SignalCollector(WeatherPort weatherPort, SensorPort sensorPort, ParcelPort parcelPort) {
        this.weatherPort = weatherPort;
        this.sensorPort = sensorPort;
        this.parcelPort = parcelPort;
    }

    /**
     * Collecte les signaux d'une parcelle.
     *
     * @param parcelId    parcelle ciblee
     * @param horizonDays horizon demande, deja valide
     * @param reference   instant de reference, injecte pour rendre les tests deterministes
     * @return signaux complets, jamais null
     */
    public ParcelSignals collect(UUID parcelId, int horizonDays, Instant reference) {
        LocalDate from = LocalDate.ofInstant(reference, java.time.ZoneOffset.UTC);
        List<String> degradation = new ArrayList<>();

        List<DailyWeather> weather = safeWeather(parcelId, from, horizonDays);
        boolean weatherStale = weather.size() < horizonDays;
        if (weatherStale) {
            degradation.add(DegradedReason.WEATHER_STALE.name());
        }

        ProbeSnapshot probe = safeProbe(parcelId);
        if (probe.stale()) {
            degradation.add(DegradedReason.SENSOR_STALE.name());
        }

        Double quota = resolvedQuota(parcelId);

        return new ParcelSignals(parcelId, horizonDays, weather, probe.meanHumidityPct(),
                quota, probe.stale(), weatherStale, degradation);
    }

    private List<DailyWeather> safeWeather(UUID parcelId, LocalDate from, int horizonDays) {
        try {
            List<DailyWeather> days = weatherPort.fetch(parcelId, from, horizonDays);
            return days == null ? List.of() : days;
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    private ProbeSnapshot safeProbe(UUID parcelId) {
        try {
            ProbeSnapshot snapshot = sensorPort.fetch(parcelId);
            return snapshot == null ? ProbeSnapshot.unavailable() : snapshot;
        } catch (RuntimeException e) {
            return ProbeSnapshot.unavailable();
        }
    }

    private Double resolvedQuota(UUID parcelId) {
        try {
            ParcelSnapshot parcel = parcelPort.fetch(parcelId);
            return parcel == null ? null : parcel.waterQuotaM3Ha();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Verifie qu'un horizon est supporte. */
    static boolean horizonSupported(int horizonDays) {
        return ma.olivesmart.common.domain.irrigation.IrrigationConstants
                .isSupportedHorizon(horizonDays);
    }

    /** Nombre de jours separant deux dates, utilise par les tests. */
    static long daysBetween(LocalDate from, LocalDate to) {
        return ChronoUnit.DAYS.between(from, to);
    }
}
