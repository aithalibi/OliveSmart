package ma.olivesmart.report.infrastructure;

import ma.olivesmart.report.domain.AlertLogEntry;
import ma.olivesmart.report.domain.AlertLogQuery;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Adaptateur qui relie le port de lecture des alertes au depot Spring Data. */
@Component
public class AlertLogQueryAdapter implements AlertLogQuery {

    private final AlertLogRepository repository;

    public AlertLogQueryAdapter(AlertLogRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<AlertLogEntry> findForParcel(UUID parcelId, Instant from, Instant to) {
        return repository.findForParcel(parcelId, from, to);
    }
}
