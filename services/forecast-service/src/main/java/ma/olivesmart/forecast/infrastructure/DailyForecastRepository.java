package ma.olivesmart.forecast.infrastructure;

import ma.olivesmart.forecast.domain.DailyForecast;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DailyForecastRepository extends JpaRepository<DailyForecast, Long> {

    Optional<DailyForecast> findByParcelIdAndDay(UUID parcelId, LocalDate day);

    List<DailyForecast> findByParcelIdAndDayBetweenOrderByDayAsc(UUID parcelId, LocalDate from, LocalDate to);
}
