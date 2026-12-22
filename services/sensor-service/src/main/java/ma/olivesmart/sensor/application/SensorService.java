package ma.olivesmart.sensor.application;

import ma.olivesmart.common.domain.exception.DomainException;
import ma.olivesmart.common.domain.irrigation.IrrigationConstants;
import ma.olivesmart.common.messaging.event.Events;
import ma.olivesmart.sensor.api.SensorDtos;
import ma.olivesmart.sensor.config.SensorMessagingConfig.SensorEventPublisher;
import ma.olivesmart.sensor.domain.ReadingFreshness;
import ma.olivesmart.sensor.domain.Sensor;
import ma.olivesmart.sensor.domain.SensorReading;
import ma.olivesmart.sensor.infrastructure.SensorReadingRepository;
import ma.olivesmart.sensor.infrastructure.SensorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Cas d'usage des capteurs : enregistrement des sondes, ingestion des releves, fraicheur. */
@Service
public class SensorService {

    private static final int MAX_READINGS_PER_QUERY = 5000;

    private final SensorRepository sensors;
    private final SensorReadingRepository readings;
    private final SensorEventPublisher publisher;

    public SensorService(SensorRepository sensors, SensorReadingRepository readings, SensorEventPublisher publisher) {
        this.sensors = sensors;
        this.readings = readings;
        this.publisher = publisher;
    }

    @Transactional
    public SensorDtos.SensorView registerSensor(UUID parcelId, String serial, String type, int depthCm) {
        if (parcelId == null) {
            throw new IllegalArgumentException("L'identifiant de parcelle est obligatoire");
        }
        String normalisedSerial = serial == null ? "" : serial.trim();
        if (normalisedSerial.isEmpty()) {
            throw new IllegalArgumentException("Le numero de serie est obligatoire");
        }
        if (sensors.existsBySerial(normalisedSerial)) {
            throw new DomainException("SENSOR_SERIAL_ALREADY_USED",
                    "Une sonde porte deja le numero de serie " + normalisedSerial);
        }

        Sensor sensor = new Sensor(UUID.randomUUID(), parcelId, normalisedSerial, type.trim(), depthCm);
        sensors.save(sensor);
        publisher.sensorRegistered(new Events.SensorRegistered(sensor.getParcelId(), sensor.getId(),
                sensor.getSerial(), sensor.getType()));
        return toView(sensor);
    }

    @Transactional(readOnly = true)
    public List<SensorDtos.SensorView> listSensors(UUID parcelId) {
        return sensors.findByParcelIdOrderByInstalledAtAsc(parcelId).stream()
                .map(SensorService::toView)
                .toList();
    }

    @Transactional
    public SensorDtos.ReadingView ingestReading(UUID sensorId, Instant measuredAt,
                                                double humidityPct, Double temperatureC) {
        ReadingFreshness.validateHumidity(humidityPct);
        if (measuredAt == null) {
            throw new IllegalArgumentException("L'horodatage de mesure est obligatoire");
        }

        Sensor sensor = sensors.findById(sensorId)
                .orElseThrow(() -> new DomainException("SENSOR_NOT_FOUND", "Sonde inconnue : " + sensorId));

        // Detection de trou : le releve precedent est trop ancien avant celui-ci.
        readings.findFirstBySensorIdAndMeasuredAtBeforeOrderByMeasuredAtDesc(sensorId, measuredAt)
                .filter(previous -> Duration.between(previous.getMeasuredAt(), measuredAt).toDays()
                        > IrrigationConstants.PROBE_MAX_AGE_DAYS)
                .ifPresent(previous -> publisher.sensorStale(new Events.SensorStale(
                        sensor.getParcelId(),
                        sensorId,
                        Duration.between(previous.getMeasuredAt(), measuredAt).toHours())));

        SensorReading saved = readings.save(
                new SensorReading(sensorId, sensor.getParcelId(), measuredAt, humidityPct, temperatureC));

        publisher.readingIngested(new Events.SensorReadingIngested(sensor.getParcelId(), sensorId,
                measuredAt, humidityPct));

        return toView(saved);
    }

    @Transactional(readOnly = true)
    public List<SensorDtos.ReadingView> listReadings(UUID sensorId, Instant from, Instant to) {
        if (!sensors.existsById(sensorId)) {
            throw new DomainException("SENSOR_NOT_FOUND", "Sonde inconnue : " + sensorId);
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("La borne basse depasse la borne haute");
        }

        List<SensorReading> found = (from != null && to != null)
                ? readings.findBySensorIdAndMeasuredAtBetweenOrderByMeasuredAtAsc(sensorId, from, to)
                : readings.findBySensorIdOrderByMeasuredAtDesc(sensorId);
        if (found.size() > MAX_READINGS_PER_QUERY) {
            throw new IllegalArgumentException("Plage trop large : " + MAX_READINGS_PER_QUERY
                    + " releves maximum par requete, affinez les bornes");
        }
        return found.stream().map(SensorService::toView).toList();
    }

    @Transactional(readOnly = true)
    public SensorDtos.ParcelFreshness freshness(UUID parcelId) {
        LocalDateTime now = LocalDateTime.ofInstant(Instant.now(), ZoneId.systemDefault());
        List<SensorReading> latest = readings.findLatestPerSensor(parcelId);
        List<SensorDtos.SensorFreshness> views = new ArrayList<>(latest.size());

        long mostRecentAgeHours = Long.MAX_VALUE;
        boolean anyStale = latest.isEmpty();
        for (SensorReading reading : latest) {
            ReadingFreshness freshness = ReadingFreshness.of(
                    LocalDateTime.ofInstant(reading.getMeasuredAt(), ZoneId.systemDefault()), now,
                    IrrigationConstants.PROBE_MAX_AGE_DAYS);
            String serial = sensors.findById(reading.getSensorId()).map(Sensor::getSerial).orElse(null);
            views.add(new SensorDtos.SensorFreshness(reading.getSensorId(), serial, reading.getMeasuredAt(),
                    freshness.isStale(), freshness.ageHours(),
                    reading.getHumidityPct(), reading.getTemperatureC()));
            mostRecentAgeHours = Math.min(mostRecentAgeHours, freshness.ageHours());
            anyStale = anyStale || freshness.isStale();
        }
        return new SensorDtos.ParcelFreshness(parcelId, views,
                latest.isEmpty() ? 0L : mostRecentAgeHours, anyStale);
    }

    private static SensorDtos.SensorView toView(Sensor sensor) {
        return new SensorDtos.SensorView(sensor.getId(), sensor.getParcelId(), sensor.getSerial(),
                sensor.getType(), sensor.getDepthCm(), sensor.getInstalledAt(), sensor.isActive());
    }

    private static SensorDtos.ReadingView toView(SensorReading reading) {
        return new SensorDtos.ReadingView(reading.getId(), reading.getSensorId(), reading.getMeasuredAt(),
                reading.getHumidityPct(), reading.getTemperatureC());
    }
}
