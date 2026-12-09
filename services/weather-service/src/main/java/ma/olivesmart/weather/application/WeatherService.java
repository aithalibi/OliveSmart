package ma.olivesmart.weather.application;

import ma.olivesmart.common.domain.exception.DomainException;
import ma.olivesmart.common.messaging.event.Events;
import ma.olivesmart.weather.api.WeatherDtos;
import ma.olivesmart.weather.domain.DailyWeather;
import ma.olivesmart.weather.domain.WeatherObservation;
import ma.olivesmart.weather.infrastructure.WeatherEventPublisher;
import ma.olivesmart.weather.infrastructure.WeatherObservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** Cas d'usage meteo : ingestion, calcul ET0 et consultation. */
@Service
public class WeatherService {

    private static final int MAX_RANGE_DAYS = 366;

    private final WeatherObservationRepository repository;
    private final Et0Calculator et0Calculator;
    private final WeatherEventPublisher eventPublisher;

    public WeatherService(WeatherObservationRepository repository,
                          Et0Calculator et0Calculator,
                          WeatherEventPublisher eventPublisher) {
        this.repository = repository;
        this.et0Calculator = et0Calculator;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public Et0Result ingest(WeatherDtos.ObservationRequest request, String correlationId) {
        if (request.tminC() > request.tmeanC() || request.tmeanC() > request.tmaxC()) {
            throw new DomainException("WEATHER_TEMPERATURE_INCONSISTENT",
                    "Les temperatures doivent verifier tmin <= tmean <= tmax");
        }

        DailyWeather daily = new DailyWeather(request.day(), request.tmeanC(), request.tmaxC(), request.tminC(),
                request.humidityPct(), request.windMs(), request.solarMj(), request.rainfallMm());

        WeatherObservation observation = repository.findByStationIdAndDay(request.stationId(), request.day())
                .orElse(null);
        if (observation == null) {
            observation = new WeatherObservation(request.stationId(), request.day(), request.tmeanC(),
                    request.tmaxC(), request.tminC(), request.humidityPct(), request.windMs(), request.solarMj(),
                    request.rainfallMm(), request.lat(), request.lon(), request.elevationM());
        } else {
            observation.update(request.tmeanC(), request.tmaxC(), request.tminC(), request.humidityPct(),
                    request.windMs(), request.solarMj(), request.rainfallMm(), request.lat(), request.lon(),
                    request.elevationM());
        }
        repository.saveAndFlush(observation);

        Et0Result result = et0Calculator.compute(daily, request.lat(), request.elevationM());
        eventPublisher.publishEt0Computed(null, correlationId, new Events.Et0Computed(
                null, result.day(), result.et0Mm(), result.kc(), result.etcMm()));
        return result;
    }

    @Transactional(readOnly = true)
    public List<Et0Result> et0(String stationId, double lat, double lon, double elevationM,
                               LocalDate from, LocalDate to) {
        validateRange(from, to);
        List<WeatherObservation> observations = getObservations(stationId, from, to);
        return observations.stream()
                .map(o -> et0Calculator.compute(o.toDailyWeather(), lat, elevationM))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<WeatherDtos.ObservationView> observations(String stationId, LocalDate from, LocalDate to) {
        validateRange(from, to);
        return getObservations(stationId, from, to).stream()
                .map(WeatherDtos.ObservationView::from)
                .toList();
    }

    private List<WeatherObservation> getObservations(String stationId, LocalDate from, LocalDate to) {
        if (from == null && to == null) {
            return repository.findByStationIdOrderByDayAsc(stationId);
        }
        LocalDate start = from != null ? from : to.minusDays(MAX_RANGE_DAYS);
        LocalDate end = to != null ? to : from.plusDays(MAX_RANGE_DAYS);
        return repository.findByStationIdAndDayBetweenOrderByDayAsc(stationId, start, end);
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        if (from != null && to != null) {
            if (to.isBefore(from)) {
                throw new IllegalArgumentException("La date de fin precede la date de debut");
            }
            if (ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS) {
                throw new IllegalArgumentException(
                        "La plage demandee depasse " + MAX_RANGE_DAYS + " jours");
            }
        } else if (from != null && ChronoUnit.DAYS.between(from, LocalDate.now()) > MAX_RANGE_DAYS) {
            throw new IllegalArgumentException("La plage demandee depasse " + MAX_RANGE_DAYS + " jours");
        } else if (to != null && ChronoUnit.DAYS.between(LocalDate.now(), to) > MAX_RANGE_DAYS) {
            throw new IllegalArgumentException("La plage demandee depasse " + MAX_RANGE_DAYS + " jours");
        }
    }
}
