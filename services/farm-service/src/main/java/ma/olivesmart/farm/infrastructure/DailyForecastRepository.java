package ma.olivesmart.farm.infrastructure;

import ma.olivesmart.farm.domain.DailyForecast;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DailyForecastRepository extends JpaRepository<DailyForecast, Long> {

    List<DailyForecast> findByParcelIdAndDayBetweenOrderByDayAsc(UUID parcelId, LocalDate from,
                                                                  LocalDate to);

    Optional<DailyForecast> findByParcelIdAndDay(UUID parcelId, LocalDate day);

    void deleteByParcelIdAndDayBetween(UUID parcelId, LocalDate from, LocalDate to);
}
