package ma.olivesmart.report.infrastructure;

import ma.olivesmart.report.domain.IrrigationLogEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Depot Spring Data du journal d'irrigation. */
public interface IrrigationLogRepository extends JpaRepository<IrrigationLogEntry, Long> {

    @Query("select e from IrrigationLogEntry e where e.parcelId = :parcelId "
            + "and e.issuedAt >= :from and e.issuedAt <= :to order by e.issuedAt asc")
    List<IrrigationLogEntry> findForParcel(@Param("parcelId") UUID parcelId,
                                           @Param("from") Instant from,
                                           @Param("to") Instant to);

    @Query("select e from IrrigationLogEntry e where e.issuedAt >= :from and e.issuedAt <= :to "
            + "order by e.issuedAt asc")
    List<IrrigationLogEntry> findBetween(@Param("from") Instant from, @Param("to") Instant to);

    boolean existsByRecommendationId(UUID recommendationId);
}
