package ma.olivesmart.farm.infrastructure;

import ma.olivesmart.farm.domain.WeatherObservation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WeatherObservationRepository extends JpaRepository<WeatherObservation, Long> {

    Optional<WeatherObservation> findByStationIdAndDay(String stationId, LocalDate day);

    List<WeatherObservation> findByParcelIdAndDayBetweenOrderByDayAsc(UUID parcelId, LocalDate from,
                                                                      LocalDate to);

    Optional<WeatherObservation> findFirstByParcelIdOrderByDayDesc(UUID parcelId);
}
