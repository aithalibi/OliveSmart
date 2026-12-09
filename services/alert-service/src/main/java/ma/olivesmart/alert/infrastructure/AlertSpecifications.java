package ma.olivesmart.alert.infrastructure;

import ma.olivesmart.alert.domain.Alert;
import ma.olivesmart.alert.domain.AlertStatus;
import ma.olivesmart.alert.domain.Severity;
import org.springframework.data.jpa.domain.Specification;

import java.util.UUID;

/** Filtres combinables utilises par la recherche d'alertes. */
public final class AlertSpecifications {

    private AlertSpecifications() {
    }

    public static Specification<Alert> byParcel(UUID parcelId) {
        return parcelId == null ? null : (root, query, cb) -> cb.equal(root.get("parcelId"), parcelId);
    }

    public static Specification<Alert> byStatus(AlertStatus status) {
        return status == null ? null : (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    public static Specification<Alert> bySeverity(Severity severity) {
        return severity == null ? null : (root, query, cb) -> cb.equal(root.get("severity"), severity);
    }
}
