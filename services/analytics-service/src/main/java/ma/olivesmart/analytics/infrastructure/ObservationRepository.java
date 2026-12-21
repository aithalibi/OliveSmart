package ma.olivesmart.analytics.infrastructure;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import ma.olivesmart.analytics.domain.Observation;

import org.springframework.data.jpa.repository.JpaRepository;

/** Observations dose appliquee / dose predite. */
public interface ObservationRepository extends JpaRepository<Observation, UUID> {

    List<Observation> findByDayBetweenOrderByDayAsc(LocalDate from, LocalDate to);

    List<Observation> findByParcelIdAndDayBetweenOrderByDayAsc(UUID parcelId, LocalDate from,
                                                               LocalDate to);

    List<Observation> findByReferenceTrueOrderByDayAsc();

    List<Observation> findByDayAfterOrderByDayAsc(LocalDate day);

    long countByDayAfter(LocalDate day);
}
