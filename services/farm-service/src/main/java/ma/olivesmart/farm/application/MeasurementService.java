package ma.olivesmart.farm.application;

import ma.olivesmart.common.domain.exception.DomainException;
import ma.olivesmart.farm.api.MeasurementDtos.DayPoint;
import ma.olivesmart.farm.api.MeasurementDtos.ForecastView;
import ma.olivesmart.farm.api.MeasurementDtos.IngestReadingRequest;
import ma.olivesmart.farm.api.MeasurementDtos.ParcelFreshness;
import ma.olivesmart.farm.api.MeasurementDtos.RainSumView;
import ma.olivesmart.farm.api.MeasurementDtos.ReadingView;
import ma.olivesmart.farm.api.MeasurementDtos.RegisterSensorRequest;
import ma.olivesmart.farm.api.MeasurementDtos.SensorFreshness;
import ma.olivesmart.farm.api.MeasurementDtos.SensorView;
import ma.olivesmart.farm.api.MeasurementDtos.WeatherObservationRequest;
import ma.olivesmart.farm.api.MeasurementDtos.WeatherObservationView;
import ma.olivesmart.farm.domain.DailyForecast;
import ma.olivesmart.farm.domain.MeasureSource;
import ma.olivesmart.farm.domain.Sensor;
import ma.olivesmart.farm.domain.SensorReading;
import ma.olivesmart.farm.domain.WeatherObservation;
import ma.olivesmart.farm.infrastructure.DailyForecastRepository;
import ma.olivesmart.farm.infrastructure.SensorReadingRepository;
import ma.olivesmart.farm.infrastructure.SensorRepository;
import ma.olivesmart.farm.infrastructure.WeatherObservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Mesures terrain et previsions d'une parcelle.
 *
 * <p>Ce service remplace, pour le MVP, les anciens services weather, sensor et
 * forecast : les releves meteo, les sondes, leurs lectures et les previsions
 * vivent desormais dans la base de farm-service. Les controles d'acces
 * reutilisent {@link ParcelService} pour rester coherents avec les parcelles.</p>
 */
@Service
@Transactional
public class MeasurementService {

    /** Seuil au-dela duquel une prevision pluvieuse annule l'irrigation. */
    public static final double RAIN_SKIP_THRESHOLD_MM = 15.0;

    /** Age au-dela duquel un releve de sonde est considere comme perime. */
    public static final int PROBE_MAX_AGE_DAYS = 3;

    private static final int DEFAULT_HORIZON_DAYS = 7;
    private static final int MAX_HORIZON_DAYS = ClimatologicalForecastProvider.MAX_HORIZON_DAYS;

    private final ParcelService parcels;
    private final WeatherObservationRepository observations;
    private final SensorRepository sensors;
    private final SensorReadingRepository readings;
    private final DailyForecastRepository forecasts;
    private final ClimatologicalForecastProvider climatology;

    public MeasurementService(ParcelService parcels, WeatherObservationRepository observations,
                              SensorRepository sensors, SensorReadingRepository readings,
                              DailyForecastRepository forecasts,
                              ClimatologicalForecastProvider climatology) {
        this.parcels = parcels;
        this.observations = observations;
        this.sensors = sensors;
        this.readings = readings;
        this.forecasts = forecasts;
        this.climatology = climatology;
    }

    // ------------------------------------------------------------------ meteo

    /** Enregistre ou remplace le releve du jour pour la parcelle. */
    public WeatherObservationView upsertObservation(UUID parcelId, WeatherObservationRequest request) {
        parcels.requireReadableParcel(parcelId);
        String stationId = stationId(parcelId);
        WeatherObservation observation = observations.findByStationIdAndDay(stationId, request.day())
                .map(existing -> {
                    existing.update(request.tmaxC(), request.tminC(), request.humidityPct(),
                            request.windMs(), request.solarMj(), request.rainfallMm(),
                            request.et0Mm(), MeasureSource.MANUAL);
                    return existing;
                })
                .orElseGet(() -> new WeatherObservation(stationId, parcelId, request.day(),
                        request.tmaxC(), request.tminC(), request.humidityPct(), request.windMs(),
                        request.solarMj(), request.rainfallMm(), request.et0Mm(),
                        MeasureSource.MANUAL));
        return WeatherObservationView.of(observations.save(observation));
    }

    @Transactional(readOnly = true)
    public List<WeatherObservationView> observations(UUID parcelId, int days) {
        parcels.requireReadableParcel(parcelId);
        LocalDate to = LocalDate.now();
        LocalDate from = to.minusDays(Math.max(days, 1) - 1L);
        return observations.findByParcelIdAndDayBetweenOrderByDayAsc(parcelId, from, to).stream()
                .map(WeatherObservationView::of)
                .toList();
    }

    // ------------------------------------------------------------------ sondes

    public SensorView registerSensor(RegisterSensorRequest request) {
        parcels.requireReadableParcel(request.parcelId());
        sensors.findBySerial(request.serial().trim()).ifPresent(existing -> {
            throw new DomainException("SENSOR_SERIAL_TAKEN",
                    "Le numero de serie est deja enregistre : " + existing.getSerial());
        });
        Sensor sensor = new Sensor(UUID.randomUUID(), request.parcelId(), request.serial(),
                request.type(), request.depthCm());
        return SensorView.of(sensors.save(sensor));
    }

    @Transactional(readOnly = true)
    public List<SensorView> sensors(UUID parcelId) {
        parcels.requireReadableParcel(parcelId);
        return sensors.findByParcelIdOrderByInstalledAtDesc(parcelId).stream()
                .map(SensorView::of)
                .toList();
    }

    public ReadingView ingestReading(UUID sensorId, IngestReadingRequest request) {
        Sensor sensor = requireSensor(sensorId);
        parcels.requireReadableParcel(sensor.getParcelId());
        SensorReading reading = new SensorReading(sensorId, sensor.getParcelId(),
                request.measuredAt(), request.humidityPct(), request.temperatureC());
        return ReadingView.of(readings.save(reading));
    }

    @Transactional(readOnly = true)
    public List<ReadingView> readings(UUID parcelId) {
        parcels.requireReadableParcel(parcelId);
        return readings.findTop200ByParcelIdOrderByMeasuredAtDesc(parcelId).stream()
                .map(ReadingView::of)
                .toList();
    }

    /**
     * Fraicheur des sondes d'une parcelle, consommee par irrigation-service.
     *
     * @param parcelId parcelle concernee
     * @return une entree par sonde active et la synthese de fraicheur
     */
    @Transactional(readOnly = true)
    public ParcelFreshness freshness(UUID parcelId) {
        parcels.requireReadableParcel(parcelId);
        Instant now = Instant.now();
        List<SensorFreshness> entries = new ArrayList<>();
        Double mostRecentAgeHours = null;
        boolean anyStale = false;

        List<Sensor> actives = sensors.findByParcelIdOrderByInstalledAtDesc(parcelId).stream()
                .filter(Sensor::isActive)
                .toList();
        if (actives.isEmpty()) {
            return new ParcelFreshness(parcelId, List.of(), null, true);
        }
        for (Sensor sensor : actives) {
            SensorReading last = readings.findTop50BySensorIdOrderByMeasuredAtDesc(sensor.getId())
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (last == null) {
                entries.add(new SensorFreshness(sensor.getId(), sensor.getSerial(), null, null, null, true));
                anyStale = true;
                continue;
            }
            double ageHours = Duration.between(last.getMeasuredAt(), now).toMinutes() / 60.0;
            boolean stale = ageHours > PROBE_MAX_AGE_DAYS * 24.0;
            anyStale = anyStale || stale;
            if (mostRecentAgeHours == null || ageHours < mostRecentAgeHours) {
                mostRecentAgeHours = ageHours;
            }
            entries.add(new SensorFreshness(sensor.getId(), sensor.getSerial(), last.getHumidityPct(),
                    last.getMeasuredAt(), round2(ageHours), stale));
        }
        return new ParcelFreshness(parcelId, entries, mostRecentAgeHours == null ? null
                : round2(mostRecentAgeHours), anyStale);
    }

    // -------------------------------------------------------------- previsions

    /**
     * Previsions d'une parcelle.
     *
     * <p>Les jours deja persistes sont reutilises ; les jours manquants sont
     * produits par le generateur climatologique et enregistres avec
     * {@code source = ESTIMATED}. Le resultat ne contient jamais d'observation
     * presentee comme une prevision.</p>
     */
    public ForecastView forecast(UUID parcelId, int horizonDays) {
        parcels.requireReadableParcel(parcelId);
        int horizon = horizonDays <= 0 ? DEFAULT_HORIZON_DAYS : Math.min(horizonDays, MAX_HORIZON_DAYS);
        LocalDate from = LocalDate.now();
        LocalDate to = from.plusDays(horizon - 1L);

        List<DailyForecast> stored = new ArrayList<>(
                forecasts.findByParcelIdAndDayBetweenOrderByDayAsc(parcelId, from, to));
        boolean missing = stored.size() < horizon;
        if (missing) {
            for (DailyForecast generated : climatology.forecast(parcelId, from, horizon)) {
                boolean known = stored.stream()
                        .anyMatch(f -> f.getDay().equals(generated.getDay()));
                if (known) {
                    continue;
                }
                stored.add(forecasts.save(generated));
            }
            stored.sort((a, b) -> a.getDay().compareTo(b.getDay()));
        }

        double rainSum = stored.stream().mapToDouble(DailyForecast::getRainMm).sum();
        double et0Sum = stored.stream().mapToDouble(DailyForecast::getEt0Mm).sum();
        String source = stored.stream().allMatch(f -> f.getSource() == MeasureSource.OBSERVED)
                ? MeasureSource.OBSERVED.name() : MeasureSource.ESTIMATED.name();
        return new ForecastView(parcelId, from, to, stored.size(), round2(rainSum), round2(et0Sum),
                source, stored.stream().map(DayPoint::of).toList());
    }

    /** Cumul pluvieux sur l'horizon et franchissement du seuil d'annulation. */
    @Transactional(readOnly = true)
    public RainSumView rainSum(UUID parcelId, int horizonDays) {
        ForecastView view = forecast(parcelId, horizonDays);
        return new RainSumView(view.rainSumMm(), view.rainSumMm() >= RAIN_SKIP_THRESHOLD_MM);
    }

    // ------------------------------------------------------------------ outils

    /** Identifiant de station stable pour une parcelle du MVP. */
    static String stationId(UUID parcelId) {
        return "parcel-" + parcelId;
    }

    private Sensor requireSensor(UUID sensorId) {
        return sensors.findById(sensorId)
                .orElseThrow(() -> new DomainException("SENSOR_NOT_FOUND",
                        "Sonde inconnue : " + sensorId));
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
