package ma.olivesmart.report.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Port de lecture du journal des alertes, symetrique de {@link IrrigationLogQuery}. */
public interface AlertLogQuery {

    List<AlertLogEntry> findForParcel(UUID parcelId, Instant from, Instant to);
}
