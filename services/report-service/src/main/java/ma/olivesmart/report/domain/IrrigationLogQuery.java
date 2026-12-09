package ma.olivesmart.report.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Port de lecture du journal d'irrigation.
 *
 * <p>Il isole l'arithmetique d'agregation de la persistance : les tests unitaires
 * l'implementent en memoire, tandis que l'adaptateur JPA le relie a PostgreSQL.</p>
 */
public interface IrrigationLogQuery {

    List<IrrigationLogEntry> findForParcel(UUID parcelId, Instant from, Instant to);

    List<IrrigationLogEntry> findBetween(Instant from, Instant to);
}

