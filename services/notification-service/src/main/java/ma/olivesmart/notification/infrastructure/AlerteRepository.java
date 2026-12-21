package ma.olivesmart.notification.infrastructure;

import java.util.List;
import java.util.UUID;

import ma.olivesmart.notification.domain.Alerte;

import org.springframework.data.jpa.repository.JpaRepository;

/** Alertes a notifier. */
public interface AlerteRepository extends JpaRepository<Alerte, UUID> {

    List<Alerte> findAllByOrderByCreeLeDesc();

    List<Alerte> findByTraiteeLeIsNullOrderByCreeLeDesc();
}
