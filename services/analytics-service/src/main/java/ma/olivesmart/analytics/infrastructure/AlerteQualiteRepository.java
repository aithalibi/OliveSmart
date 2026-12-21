package ma.olivesmart.analytics.infrastructure;

import java.util.List;
import java.util.UUID;

import ma.olivesmart.analytics.domain.AlerteQualite;

import org.springframework.data.jpa.repository.JpaRepository;

/** Alertes de qualite. */
public interface AlerteQualiteRepository extends JpaRepository<AlerteQualite, UUID> {

    List<AlerteQualite> findAllByOrderByLeveeLeDesc();

    List<AlerteQualite> findByResolueLeIsNullOrderByLeveeLeDesc();
}
