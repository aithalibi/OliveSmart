package ma.olivesmart.notification.infrastructure;

import java.util.List;
import java.util.UUID;

import ma.olivesmart.notification.domain.Abonnement;

import org.springframework.data.jpa.repository.JpaRepository;

/** Abonnements par utilisateur et par type d'alerte. */
public interface AbonnementRepository extends JpaRepository<Abonnement, UUID> {

    List<Abonnement> findByUtilisateurIdOrderByCreeLeDesc(UUID utilisateurId);

    List<Abonnement> findByTypeAlerteAndActifTrue(String typeAlerte);
}
