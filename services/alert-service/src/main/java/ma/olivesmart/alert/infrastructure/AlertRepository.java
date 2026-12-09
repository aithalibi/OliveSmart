package ma.olivesmart.alert.infrastructure;

import ma.olivesmart.alert.domain.Alert;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

public interface AlertRepository extends JpaRepository<Alert, UUID>, JpaSpecificationExecutor<Alert> {

    boolean existsByParcelIdAndCode(UUID parcelId, String code);
}
