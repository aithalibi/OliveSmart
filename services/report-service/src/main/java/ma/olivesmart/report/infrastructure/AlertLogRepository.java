package ma.olivesmart.report.infrastructure;

import ma.olivesmart.report.domain.AlertLogEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Depot Spring Data du journal des alertes. */
public interface AlertLogRepository extends JpaRepository<AlertLogEntry, Long> {

    Optional<AlertLogEntry> findByAlertId(UUID alertId);

    @Query("select a from AlertLogEntry a where a.parcelId = :parcelId "
            + "and a.raisedAt >= :from and a.raisedAt <= :to order by a.raisedAt asc")
    List<AlertLogEntry> findForParcel(@Param("parcelId") UUID parcelId,
                                      @Param("from") Instant from,
                                      @Param("to") Instant to);
}
