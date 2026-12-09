package ma.olivesmart.forecast.application;

import ma.olivesmart.common.domain.irrigation.IrrigationConstants;
import ma.olivesmart.common.messaging.event.DomainEvent;
import ma.olivesmart.common.messaging.event.Events;
import ma.olivesmart.forecast.api.ForecastDtos;
import ma.olivesmart.forecast.config.ForecastMessagingConfig;
import ma.olivesmart.forecast.config.ForecastProperties;
import ma.olivesmart.forecast.domain.DailyForecast;
import ma.olivesmart.forecast.domain.DailyForecastPoint;
import ma.olivesmart.forecast.infrastructure.DailyForecastRepository;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Cas d'usage de prevision : calcul, persistance (upsert), publication de
 * l'evenement {@code ForecastUpdated} et lecture des agregats de pluie.
 */
@Service
public class ForecastService {

    private static final int MIN_HORIZON = 1;
    private static final int MAX_HORIZON = 14;

    private final ForecastProvider provider;
    private final DailyForecastRepository repository;
    private final RabbitTemplate rabbitTemplate;
    private final ForecastProperties properties;

    public ForecastService(ForecastProvider provider, DailyForecastRepository repository,
                           RabbitTemplate rabbitTemplate, ForecastProperties properties) {
        this.provider = provider;
        this.repository = repository;
        this.rabbitTemplate = rabbitTemplate;
        this.properties = properties;
    }

    @Transactional
    public ForecastDtos.ForecastView forecast(UUID parcelId, LocalDate from, int horizonDays) {
        validateHorizon(horizonDays);
        List<DailyForecastPoint> points = provider.forecast(parcelId, from, horizonDays);
        persist(parcelId, points);

        LocalDate to = from.plusDays(horizonDays - 1L);
        double rainSum = points.stream().mapToDouble(DailyForecastPoint::rainMm).sum();
        double et0Sum = points.stream().mapToDouble(DailyForecastPoint::et0Mm).sum();

        publishForecastUpdated(parcelId, from, to, rainSum, et0Sum);

        List<ForecastDtos.DayPoint> days = points.stream()
                .map(ForecastService::toView)
                .toList();
        return new ForecastDtos.ForecastView(parcelId, from, to, horizonDays,
                round(rainSum), round(et0Sum), days);
    }

    @Transactional
    public ForecastDtos.RainSumView rainSum(UUID parcelId, LocalDate from, int horizonDays) {
        List<DailyForecastPoint> points = provider.forecast(parcelId, from, horizonDays);
        double rainSum = points.stream().mapToDouble(DailyForecastPoint::rainMm).sum();
        double rounded = round(rainSum);
        return new ForecastDtos.RainSumView(rounded, rounded >= IrrigationConstants.RAIN_SKIP_MM);
    }

    private void persist(UUID parcelId, List<DailyForecastPoint> points) {
        for (DailyForecastPoint point : points) {
            DailyForecast entity = repository.findByParcelIdAndDay(parcelId, point.day())
                    .orElseGet(() -> new DailyForecast(parcelId, point.day(), point.tminC(), point.tmaxC(),
                            point.humidityPct(), point.windMs(), point.solarMj(), point.rainMm(), point.et0Mm()));
            entity.updateFrom(point);
            repository.save(entity);
        }
    }

    private void publishForecastUpdated(UUID parcelId, LocalDate from, LocalDate to,
                                        double rainSum, double et0Sum) {
        Events.ForecastUpdated payload = new Events.ForecastUpdated(parcelId, from, to,
                round(rainSum), round(et0Sum), properties.modelVersion());
        DomainEvent<Events.ForecastUpdated> event =
                DomainEvent.of("ForecastUpdated", parcelId, parcelId.toString(), payload);
        rabbitTemplate.convertAndSend(ForecastMessagingConfig.FORECAST_EXCHANGE,
                ForecastMessagingConfig.FORECAST_UPDATED_ROUTING_KEY, event);
    }

    private static ForecastDtos.DayPoint toView(DailyForecastPoint point) {
        return new ForecastDtos.DayPoint(point.day(), point.tminC(), point.tmaxC(), point.humidityPct(),
                point.windMs(), point.solarMj(), point.rainMm(), point.et0Mm());
    }

    private static void validateHorizon(int horizonDays) {
        if (horizonDays < MIN_HORIZON || horizonDays > MAX_HORIZON) {
            throw new IllegalArgumentException(
                    "horizonDays doit etre compris entre " + MIN_HORIZON + " et " + MAX_HORIZON);
        }
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
