package ma.olivesmart.prediction.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import ma.olivesmart.prediction.domain.VersionModele;

import org.springframework.data.jpa.repository.JpaRepository;

/** Versions entrainees des modeles. */
public interface VersionModeleRepository extends JpaRepository<VersionModele, UUID> {

    List<VersionModele> findByModeleIdOrderByCreeLeDesc(UUID modeleId);

    Optional<VersionModele> findByModeleIdAndVersion(UUID modeleId, String version);

    Optional<VersionModele> findFirstByModeleIdAndStatutOrderByPublieLeDesc(UUID modeleId,
                                                                          ma.olivesmart.prediction.domain.StatutVersion statut);
}
