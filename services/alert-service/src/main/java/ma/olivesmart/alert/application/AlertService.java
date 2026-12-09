package ma.olivesmart.alert.application;

import ma.olivesmart.alert.domain.Alert;
import ma.olivesmart.alert.domain.AlertStatus;
import ma.olivesmart.alert.domain.Severity;
import ma.olivesmart.alert.infrastructure.AlertEventPublisher;
import ma.olivesmart.alert.infrastructure.AlertRepository;
import ma.olivesmart.alert.infrastructure.AlertSpecifications;
import ma.olivesmart.common.domain.exception.DomainException;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Cas d'usage des alertes : levee, acquittement et recherche. */
@Service
public class AlertService {

    private final AlertRepository repository;
    private final AlertEventPublisher eventPublisher;

    public AlertService(AlertRepository repository, AlertEventPublisher eventPublisher) {
        this.repository = repository;
        this.eventPublisher = eventPublisher;
    }

    /** Leve une alerte OUVERTE et publie {@code AlertRaised}. */
    @Transactional
    public Alert raise(UUID parcelId, Severity severity, String code, String message) {
        Alert alert = new Alert(UUID.randomUUID(), parcelId, Alert.requireSeverity(severity), code, message);
        repository.save(alert);
        eventPublisher.alertRaised(alert, parcelId.toString());
        return alert;
    }

    /** Acquitte une alerte et publie {@code AlertAcknowledged}. */
    @Transactional
    public Alert acknowledge(UUID alertId, UUID actorId) {
        Alert alert = repository.findById(alertId)
                .orElseThrow(() -> notFound(alertId));
        alert.acknowledge(actorId);
        eventPublisher.alertAcknowledged(alert, actorId.toString());
        return alert;
    }

    @Transactional(readOnly = true)
    public Alert find(UUID alertId) {
        return repository.findById(alertId).orElseThrow(() -> notFound(alertId));
    }

    @Transactional(readOnly = true)
    public List<Alert> search(UUID parcelId, AlertStatus status, Severity severity) {
        Specification<Alert> spec = Specification
                .where(AlertSpecifications.byParcel(parcelId))
                .and(AlertSpecifications.byStatus(status))
                .and(AlertSpecifications.bySeverity(severity));
        return repository.findAll(spec);
    }

    @Transactional(readOnly = true)
    public boolean exists(UUID parcelId, String code) {
        return repository.existsByParcelIdAndCode(parcelId, code);
    }

    private static DomainException notFound(UUID alertId) {
        return new DomainException("ALERT_NOT_FOUND", "Alerte inconnue : " + alertId);
    }
}
