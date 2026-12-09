package ma.olivesmart.weather.infrastructure;

import ma.olivesmart.weather.domain.WeatherObservation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface WeatherObservationRepository extends JpaRepository<WeatherObservation, Long> {

    Optional<WeatherObservation> findByStationIdAndDay(String stationId, LocalDate day);

    List<WeatherObservation> findByStationIdAndDayBetweenOrderByDayAsc(
            String stationId, LocalDate from, LocalDate to);

    List<WeatherObservation> findByStationIdOrderByDayAsc(String stationId);
}
