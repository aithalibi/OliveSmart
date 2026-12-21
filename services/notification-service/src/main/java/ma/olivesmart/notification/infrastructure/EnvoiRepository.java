package ma.olivesmart.notification.infrastructure;

import java.util.List;
import java.util.UUID;

import ma.olivesmart.notification.domain.Envoi;

import org.springframework.data.jpa.repository.JpaRepository;

/** Journal des envois. */
public interface EnvoiRepository extends JpaRepository<Envoi, UUID> {

    List<Envoi> findByAlerteIdOrderByCreeLeAsc(UUID alerteId);
}
