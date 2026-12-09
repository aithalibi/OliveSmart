package ma.olivesmart.report.infrastructure;

import ma.olivesmart.report.domain.IrrigationLogEntry;
import ma.olivesmart.report.domain.IrrigationLogQuery;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Adaptateur qui relie le port de lecture au depot Spring Data. */
@Component
public class IrrigationLogQueryAdapter implements IrrigationLogQuery {

    private final IrrigationLogRepository repository;

    public IrrigationLogQueryAdapter(IrrigationLogRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<IrrigationLogEntry> findForParcel(UUID parcelId, Instant from, Instant to) {
        return repository.findForParcel(parcelId, from, to);
    }

    @Override
    public List<IrrigationLogEntry> findBetween(Instant from, Instant to) {
        return repository.findBetween(from, to);
    }
}
